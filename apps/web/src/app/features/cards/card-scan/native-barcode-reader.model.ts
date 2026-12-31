/** The part of the Barcode Detection API that we use; TypeScript's DOM types do not have it. */
export interface NativeBarcodeDetector {
  detect(
    source: HTMLCanvasElement,
  ): Promise<readonly { format: string; rawValue: string }[]>;
}

export interface NativeBarcodeDetectorConstructor {
  new (options: { formats: readonly string[] }): NativeBarcodeDetector;
  getSupportedFormats(): Promise<readonly string[]>;
}
