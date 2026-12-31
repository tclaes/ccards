import type { BarcodeType } from '@ccards/api-client';

/** What the scanner read from a card. */
export interface ScannedBarcode {
  readonly cardNumber: string;
  readonly barcodeType: BarcodeType;
}

/** Looks for a supported barcode in one camera frame. */
export type BarcodeReader = (
  frame: HTMLCanvasElement,
) => Promise<ScannedBarcode | undefined>;
