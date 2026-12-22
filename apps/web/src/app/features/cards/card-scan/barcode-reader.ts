import type { BarcodeReader } from './card-scan.model';
import { createNativeBarcodeReader } from './native-barcode-reader';

/** The browser's own barcode detection where it is complete, zxing-js everywhere else. */
export async function createBarcodeReader(): Promise<BarcodeReader> {
  const native = await createNativeBarcodeReader();
  if (native) return native;

  const { createZxingBarcodeReader } = await import('./zxing-barcode-reader');
  return createZxingBarcodeReader();
}
