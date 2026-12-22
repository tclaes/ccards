import { BarcodeType } from '@ccards/api-client';
import type { BarcodeReader } from './card-scan.model';
import type { NativeBarcodeDetectorConstructor } from './native-barcode-reader.model';

const BARCODE_TYPES = new Map<string, BarcodeType>([
  ['code_128', BarcodeType.Code128],
  ['ean_13', BarcodeType.Ean13],
  ['ean_8', BarcodeType.Ean8],
  ['upc_a', BarcodeType.UpcA],
  ['qr_code', BarcodeType.QrCode],
]);

/**
 * A reader on the browser's own barcode detection, or `undefined` when it is missing or does
 * not know all our types: a detector without UPC-A would report such a card as EAN-13.
 */
export async function createNativeBarcodeReader(): Promise<
  BarcodeReader | undefined
> {
  const { BarcodeDetector } = globalThis as {
    BarcodeDetector?: NativeBarcodeDetectorConstructor;
  };
  if (!BarcodeDetector) return undefined;

  const formats = [...BARCODE_TYPES.keys()];
  const supported = await BarcodeDetector.getSupportedFormats();
  if (!formats.every((format) => supported.includes(format))) return undefined;

  const detector = new BarcodeDetector({ formats });
  return async (frame) => {
    const [barcode] = await detector.detect(frame);
    const barcodeType = BARCODE_TYPES.get(barcode?.format);
    if (!barcodeType) return undefined;
    return { cardNumber: barcode.rawValue, barcodeType };
  };
}
