import { ComponentFixture, TestBed } from '@angular/core/testing';
import { BarcodeType } from '@ccards/api-client';
import { fakeBarcodeDetector } from './barcode-detector.fake';
import { BarcodeScanner } from './barcode-scanner';
import type { ScannedBarcode } from './card-scan.model';

const stubBarcodeDetector = (...fake: Parameters<typeof fakeBarcodeDetector>) =>
  vi.stubGlobal('BarcodeDetector', fakeBarcodeDetector(...fake));

const track = { stop: vi.fn() };
const stream = {
  active: true,
  getTracks: () => [track],
} as unknown as MediaStream;

function stubCamera(getUserMedia?: () => Promise<MediaStream>) {
  const spy = getUserMedia && vi.fn(getUserMedia);
  Object.defineProperty(navigator, 'mediaDevices', {
    configurable: true,
    value: spy && { getUserMedia: spy },
  });
  return spy;
}

// jsdom has no modal dialogs, video playback or canvas, so stub what the scanner uses.
function stubBrowser(): void {
  const dialog = HTMLDialogElement.prototype;
  dialog.showModal = function (this: HTMLDialogElement) {
    this.setAttribute('open', '');
  };
  dialog.close = function (this: HTMLDialogElement) {
    this.removeAttribute('open');
    this.dispatchEvent(new Event('close'));
  };
  vi.spyOn(HTMLMediaElement.prototype, 'readyState', 'get').mockReturnValue(
    HTMLMediaElement.HAVE_ENOUGH_DATA,
  );
  vi.spyOn(HTMLVideoElement.prototype, 'videoWidth', 'get').mockReturnValue(
    1920,
  );
  vi.spyOn(HTMLVideoElement.prototype, 'videoHeight', 'get').mockReturnValue(
    1080,
  );
  vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue({
    drawImage,
  } as unknown as RenderingContext);
}

const drawImage = vi.fn();
const flush = () => new Promise((resolve) => setTimeout(resolve));

describe('BarcodeScanner', () => {
  let fixture: ComponentFixture<BarcodeScanner>;
  let closed: (ScannedBarcode | undefined)[];

  beforeEach(() => {
    vi.clearAllMocks();
    stubBrowser();
    stubBarcodeDetector(async () => []);
    closed = [];
  });

  afterEach(() => {
    Reflect.deleteProperty(navigator, 'mediaDevices');
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  async function open(): Promise<HTMLElement> {
    fixture = TestBed.createComponent(BarcodeScanner);
    fixture.componentInstance.closed.subscribe((barcode) => {
      closed.push(barcode);
      // What the page does: remove the scanner once it has closed.
      fixture.destroy();
    });
    fixture.detectChanges();
    await flush();
    return fixture.nativeElement as HTMLElement;
  }

  it('shows the rear camera in a dialog', async () => {
    const getUserMedia = stubCamera(async () => stream);
    const el = await open();
    fixture.detectChanges();

    expect(el.querySelector('dialog')?.open).toBe(true);
    expect(el.querySelector('video')?.srcObject).toBe(stream);
    expect(getUserMedia).toHaveBeenCalledWith({
      video: expect.objectContaining({ facingMode: 'environment' }),
    });
  });

  it('closes with the barcode it reads and turns the camera off', async () => {
    stubCamera(async () => stream);
    stubBarcodeDetector(async () => [
      { format: 'ean_13', rawValue: '4006381333931' },
    ]);
    await open();

    expect(closed).toEqual([
      { cardNumber: '4006381333931', barcodeType: BarcodeType.Ean13 },
    ]);
    expect(track.stop).toHaveBeenCalled();
  });

  it('reads the centred square of the video', async () => {
    stubCamera(async () => stream);
    await open();

    expect(drawImage).toHaveBeenCalledWith(
      expect.any(HTMLVideoElement),
      -420,
      0,
    );
  });

  it('keeps looking while there is no barcode', async () => {
    stubCamera(async () => stream);
    const detect = vi
      .fn()
      .mockResolvedValueOnce([])
      .mockResolvedValue([{ format: 'qr_code', rawValue: 'x' }]);
    stubBarcodeDetector(detect);
    await open();
    expect(closed).toEqual([]);

    await vi.waitFor(() => expect(closed).toHaveLength(1));
    expect(detect).toHaveBeenCalledTimes(2);
  });

  it('closes without a barcode and turns the camera off when cancelled', async () => {
    stubCamera(async () => stream);
    const el = await open();
    el.querySelector('button')?.click();

    expect(closed).toEqual([undefined]);
    expect(track.stop).toHaveBeenCalled();
  });

  it('ignores a barcode that is read after cancelling', async () => {
    stubCamera(async () => stream);
    let found: (
      barcodes: { format: string; rawValue: string }[],
    ) => void = () => undefined;
    stubBarcodeDetector(() => new Promise((resolve) => (found = resolve)));
    const el = await open();
    const dialog = el.querySelector('dialog') as HTMLDialogElement;
    // In a browser the close event follows later, unlike in the stub.
    dialog.removeAttribute('open');
    found([{ format: 'ean_13', rawValue: '4006381333931' }]);
    await flush();
    dialog.dispatchEvent(new Event('close'));

    expect(closed).toEqual([undefined]);
  });

  it('turns the camera off when it is allowed after closing', async () => {
    let allow: (stream: MediaStream) => void = () => undefined;
    stubCamera(() => new Promise((resolve) => (allow = resolve)));
    const el = await open();
    el.querySelector('button')?.click();
    expect(track.stop).not.toHaveBeenCalled();

    allow(stream);
    await flush();
    expect(track.stop).toHaveBeenCalled();
  });

  describe('when the camera cannot be used', () => {
    beforeEach(() => {
      vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    });

    const alertText = (el: HTMLElement) => {
      fixture.detectChanges();
      return el.querySelector('[role="alert"]')?.textContent;
    };

    it.each([
      ['NotAllowedError', 'need access to your camera'],
      ['NotFoundError', 'No camera is available'],
      ['NotReadableError', 'could not be started'],
    ])('explains %s', async (name, message) => {
      stubCamera(() => Promise.reject(new DOMException('failed', name)));

      expect(alertText(await open())).toContain(message);
      expect(closed).toEqual([]);
    });

    it('says there is no camera when Safari reports it as an OverconstrainedError', async () => {
      // In Safari this error is not a DOMException.
      stubCamera(() => Promise.reject({ name: 'OverconstrainedError' }));

      expect(alertText(await open())).toContain('No camera is available');
    });

    it('says there is no camera on an insecure page', async () => {
      stubCamera(undefined);

      expect(alertText(await open())).toContain('No camera is available');
    });

    it('says so when the camera stops while scanning', async () => {
      const stopped = { ...stream, active: false };
      stubCamera(async () => stopped);

      expect(alertText(await open())).toContain('No camera is available');
      expect(closed).toEqual([]);
    });

    it('turns the camera off when reading fails', async () => {
      stubCamera(async () => stream);
      stubBarcodeDetector(() => Promise.reject(new Error('detector crashed')));

      expect(alertText(await open())).toContain('could not be started');
      expect(track.stop).toHaveBeenCalled();
    });
  });
});
