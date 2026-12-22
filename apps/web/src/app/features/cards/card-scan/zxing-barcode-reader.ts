import { BarcodeType } from '@ccards/api-client';
import {
  BarcodeFormat,
  BinaryBitmap,
  DecodeHintType,
  Exception,
  GlobalHistogramBinarizer,
  HTMLCanvasElementLuminanceSource,
  HybridBinarizer,
  MultiFormatOneDReader,
  QRCodeReader,
  RGBLuminanceSource,
  type Reader,
  type Result,
} from '@zxing/library';
import type { BarcodeReader } from './card-scan.model';

const BARCODE_TYPES = new Map<BarcodeFormat, BarcodeType>([
  [BarcodeFormat.CODE_128, BarcodeType.Code128],
  [BarcodeFormat.EAN_13, BarcodeType.Ean13],
  [BarcodeFormat.EAN_8, BarcodeType.Ean8],
  [BarcodeFormat.UPC_A, BarcodeType.UpcA],
  [BarcodeFormat.QR_CODE, BarcodeType.QrCode],
]);

const HINTS = new Map<DecodeHintType, unknown>([
  [DecodeHintType.POSSIBLE_FORMATS, [...BARCODE_TYPES.keys()]],
  [DecodeHintType.TRY_HARDER, true],
]);

/**
 * A reader in plain JavaScript, for browsers without (complete) barcode detection. Import this
 * file dynamically: the decoder is large.
 */
export function createZxingBarcodeReader(): BarcodeReader {
  // Not zxing's MultiFormatReader: it logs a warning for every frame without a barcode.
  const qrDecoder = new QRCodeReader();
  const barDecoder = new MultiFormatOneDReader(HINTS);

  return async (frame) => {
    const { width, height } = frame;
    const pixels = new HTMLCanvasElementLuminanceSource(frame).getMatrix();
    const source = new RGBLuminanceSource(pixels, width, height);
    // One black point per area copes with shadows, one for the whole frame with camera noise.
    const local = new BinaryBitmap(new HybridBinarizer(source));
    const global = new BinaryBitmap(new GlobalHistogramBinarizer(source));
    const result =
      decode(qrDecoder, local) ??
      decode(qrDecoder, global) ??
      decode(barDecoder, global) ??
      decode(barDecoder, onItsSide(pixels, width, height));

    const barcodeType = result && BARCODE_TYPES.get(result.getBarcodeFormat());
    if (!barcodeType) return undefined;
    return { cardNumber: result.getText(), barcodeType };
  };
}

/**
 * The frame with rows and columns swapped, to read a card that is held upright. zxing-js can
 * rotate a canvas itself, but for some sizes (480x480) it then reads the rows shifted.
 */
function onItsSide(
  pixels: Uint8ClampedArray,
  width: number,
  height: number,
): BinaryBitmap {
  const swapped = new Uint8ClampedArray(pixels.length);
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      swapped[x * height + y] = pixels[y * width + x];
    }
  }
  return new BinaryBitmap(
    new GlobalHistogramBinarizer(
      new RGBLuminanceSource(swapped, height, width),
    ),
  );
}

function decode(decoder: Reader, image: BinaryBitmap): Result | undefined {
  try {
    return decoder.decode(image, HINTS);
  } catch (error) {
    // zxing throws its own exceptions for "no (readable) barcode here". Anything else is a
    // decoder that tripped over this frame; the next frame may well be fine.
    if (!(error instanceof Exception)) {
      console.warn('Could not decode a camera frame', error);
    }
    return undefined;
  }
}
