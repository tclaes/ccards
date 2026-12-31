import { BarcodeType } from '@ccards/api-client';
import { ALL_FORMATS, fakeBarcodeDetector } from './barcode-detector.fake';
import { createBarcodeReader } from './barcode-reader';
import { createNativeBarcodeReader } from './native-barcode-reader';

const stubBarcodeDetector = (...fake: Parameters<typeof fakeBarcodeDetector>) =>
  vi.stubGlobal('BarcodeDetector', fakeBarcodeDetector(...fake));

const frame = document.createElement('canvas');

describe('barcode reader', () => {
  afterEach(() => vi.unstubAllGlobals());

  it.each([
    ['code_128', BarcodeType.Code128],
    ['ean_13', BarcodeType.Ean13],
    ['ean_8', BarcodeType.Ean8],
    ['upc_a', BarcodeType.UpcA],
    ['qr_code', BarcodeType.QrCode],
  ])('maps the native format %s', async (format, barcodeType) => {
    stubBarcodeDetector(async () => [{ format, rawValue: '123' }]);
    const read = await createBarcodeReader();

    expect(await read(frame)).toEqual({ cardNumber: '123', barcodeType });
  });

  it('finds nothing when the native detector sees no barcode', async () => {
    stubBarcodeDetector(async () => []);
    const read = await createBarcodeReader();

    expect(await read(frame)).toBeUndefined();
  });

  it('has no native reader without the browser API', async () => {
    expect(await createNativeBarcodeReader()).toBeUndefined();
  });

  it('does not use a native detector that lacks one of our types', async () => {
    const detect = vi.fn(async () => []);
    stubBarcodeDetector(
      detect,
      ALL_FORMATS.filter((format) => format !== 'upc_a'),
    );

    expect(await createNativeBarcodeReader()).toBeUndefined();
    expect(await createBarcodeReader()).toBeTypeOf('function');
    expect(detect).not.toHaveBeenCalled();
  });
});
