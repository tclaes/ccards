import type {
  NativeBarcodeDetector,
  NativeBarcodeDetectorConstructor,
} from './native-barcode-reader.model';

export const ALL_FORMATS = ['code_128', 'ean_13', 'ean_8', 'upc_a', 'qr_code'];

/** For tests: a `BarcodeDetector` that knows `formats` and answers with `detect`. */
export function fakeBarcodeDetector(
  detect: NativeBarcodeDetector['detect'],
  formats: readonly string[] = ALL_FORMATS,
): NativeBarcodeDetectorConstructor {
  return class {
    static getSupportedFormats = async () => formats;
    detect = detect;
  };
}
