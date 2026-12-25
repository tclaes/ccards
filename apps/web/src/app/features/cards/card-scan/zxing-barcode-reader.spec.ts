import { BarcodeType } from '@ccards/api-client';
import { BarcodeFormat, QRCodeWriter } from '@zxing/library';
import { createZxingBarcodeReader } from './zxing-barcode-reader';

const SIZE = 400;
const BAR = '1';
/** The bars of 4006381333931. */
const EAN_13_MODULES =
  '10100011010100111010111101111010001001011001101010100001010000101000010111010010000101100110101';

/** A square frame with black pixels where `isDark` says so; jsdom has no real canvas. */
function frame(
  isDark: (x: number, y: number) => boolean,
  size = SIZE,
): HTMLCanvasElement {
  const data = new Uint8ClampedArray(size * size * 4).fill(255);
  for (let start = 0; start < data.length; start += 4) {
    const pixel = start / 4;
    if (isDark(pixel % size, Math.floor(pixel / size))) {
      data.fill(0, start, start + 3);
    }
  }
  const context = { getImageData: () => ({ data }) };
  const canvas = document.createElement('canvas');
  canvas.width = size;
  canvas.height = size;
  vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(
    context as unknown as RenderingContext,
  );
  return canvas;
}

/** Bars from a string of modules, `1` for black, each 3 pixels wide. */
function bars(modules: string): HTMLCanvasElement {
  const left = Math.floor((SIZE - modules.length * 3) / 2);
  return frame(
    (x, y) => y > 100 && y < 300 && modules[Math.floor((x - left) / 3)] === BAR,
  );
}

describe('zxing barcode reader', () => {
  afterEach(() => vi.restoreAllMocks());

  it.each([
    {
      cardNumber: '4006381333931',
      barcodeType: BarcodeType.Ean13,
      modules: EAN_13_MODULES,
    },
    {
      cardNumber: '96385074',
      barcodeType: BarcodeType.Ean8,
      modules:
        '1010001011010111101111010110111010101001110111001010001001011100101',
    },
    {
      cardNumber: '036000291452',
      barcodeType: BarcodeType.UpcA,
      modules:
        '10100011010111101010111100011010001101000110101010110110011101001100110101110010011101101100101',
    },
    {
      cardNumber: 'AB-1234',
      barcodeType: BarcodeType.Code128,
      modules:
        '1101001000010100011000100010110001001101110010011100110110011100101100101110011001001110100011000101100011101011',
    },
  ])('reads $barcodeType', async ({ cardNumber, barcodeType, modules }) => {
    const read = createZxingBarcodeReader();

    expect(await read(bars(modules))).toEqual({ cardNumber, barcodeType });
  });

  it.each([480, 1080])('reads an upright card at %i pixels', async (size) => {
    const top = Math.floor((size - EAN_13_MODULES.length * 3) / 2);
    const read = createZxingBarcodeReader();
    const upright = frame(
      (x, y) =>
        x > 100 && x < 300 && EAN_13_MODULES[Math.floor((y - top) / 3)] === BAR,
      size,
    );

    expect(await read(upright)).toEqual({
      cardNumber: '4006381333931',
      barcodeType: BarcodeType.Ean13,
    });
  });

  it('reads a QR code', async () => {
    const code = new QRCodeWriter().encode(
      'member:42',
      BarcodeFormat.QR_CODE,
      SIZE,
      SIZE,
      new Map(),
    );
    const read = createZxingBarcodeReader();

    expect(await read(frame((x, y) => code.get(x, y)))).toEqual({
      cardNumber: 'member:42',
      barcodeType: BarcodeType.QrCode,
    });
  });

  it('finds nothing in an empty frame, without a warning', async () => {
    const warn = vi.spyOn(console, 'warn');
    const read = createZxingBarcodeReader();

    expect(await read(frame(() => false))).toBeUndefined();
    expect(warn).not.toHaveBeenCalled();
  });

  it('passes on an unexpected failure', async () => {
    const canvas = frame(() => false);
    vi.mocked(canvas.getContext).mockImplementation(() => {
      throw new Error('canvas lost');
    });
    const read = createZxingBarcodeReader();

    await expect(read(canvas)).rejects.toThrow('canvas lost');
  });
});
