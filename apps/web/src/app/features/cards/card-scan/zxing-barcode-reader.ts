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
 * file dynamically: the decoder is large. The frame must be square, because zxing-js keeps the
 * old width and height when it rotates a frame to look for an upright barcode.
 */
export function createZxingBarcodeReader(): BarcodeReader {
  // Not zxing's MultiFormatReader: it logs a warning for every frame without a barcode.
  const qrDecoder = new QRCodeReader();
  const barDecoder = new MultiFormatOneDReader(HINTS);

  return async (frame) => {
    const source = new HTMLCanvasElementLuminanceSource(frame);
    // One black point per area copes with shadows, one for the whole frame with camera noise.
    const local = new BinaryBitmap(new HybridBinarizer(source));
    const global = new BinaryBitmap(new GlobalHistogramBinarizer(source));
    const result =
      decode(qrDecoder, local) ??
      decode(qrDecoder, global) ??
      // Last, because it rotates the frame to look for an upright barcode.
      decode(barDecoder, global);

    const barcodeType = result && BARCODE_TYPES.get(result.getBarcodeFormat());
    if (!barcodeType) return undefined;
    return { cardNumber: result.getText(), barcodeType };
  };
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
