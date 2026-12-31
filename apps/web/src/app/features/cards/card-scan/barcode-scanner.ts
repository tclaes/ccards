import {
  Component,
  DestroyRef,
  ElementRef,
  afterNextRender,
  inject,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { Button } from '@ui';
import { createBarcodeReader } from './barcode-reader';
import { NO_CAMERA, describeScanError, openCamera, stopCamera } from './camera';
import type { BarcodeReader, ScannedBarcode } from './card-scan.model';

/** Pause between two frames, so decoding leaves room for the rest of the page. */
const FRAME_PAUSE_MS = 150;

/**
 * Reads a barcode with the camera in a modal dialog. It scans for as long as it exists:
 * render it to start, remove it on `closed` to turn the camera off.
 */
@Component({
  selector: 'app-barcode-scanner',
  imports: [Button],
  template: `
    <dialog
      #dialog
      class="dialog"
      aria-labelledby="barcode-scanner-title"
      (close)="closed.emit(scanned)"
    >
      <article>
        <h1 class="title" id="barcode-scanner-title">Scan barcode</h1>
        @if (problem(); as message) {
          <p role="alert">{{ message }}</p>
        } @else {
          <video
            #video
            class="preview"
            autoplay
            playsinline
            [muted]="true"
            [srcObject]="stream()"
          ></video>
          <p>Hold the barcode of your card inside the frame.</p>
        }
        <button
          appButton
          class="cancel"
          type="button"
          autofocus
          (click)="dialog.close()"
        >
          Cancel
        </button>
      </article>
    </dialog>
  `,
  styleUrl: './barcode-scanner.css',
})
export class BarcodeScanner {
  /** The dialog closed: with the barcode that was read, or without one when the user cancelled. */
  readonly closed = output<ScannedBarcode | undefined>();

  protected readonly stream = signal<MediaStream | null>(null);
  protected readonly problem = signal<string | undefined>(undefined);
  protected scanned?: ScannedBarcode;

  // Not `#`: Angular cannot reach a native private field for a query.
  private readonly dialog =
    viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  private readonly video = viewChild<ElementRef<HTMLVideoElement>>('video');
  readonly #frame = document.createElement('canvas');
  #destroyed = false;

  constructor() {
    afterNextRender(() => {
      this.dialog().nativeElement.showModal();
      void this.#scan();
    });
    inject(DestroyRef).onDestroy(() => {
      this.#destroyed = true;
      stopCamera(this.stream());
    });
  }

  async #scan(): Promise<void> {
    try {
      const stream = await openCamera();
      // Closed while the browser was asking for permission.
      if (this.#destroyed) return stopCamera(stream);
      this.stream.set(stream);

      const barcode = await this.#readUntilFound(
        stream,
        await createBarcodeReader(),
      );
      const dialog = this.dialog().nativeElement;
      // Cancelled while the last frame was being read: the close event is still to come.
      if (!barcode || !dialog.open) return;
      this.scanned = barcode;
      // Closing first gives the focus back to the button that opened the scanner.
      dialog.close();
    } catch (error) {
      console.warn('Could not scan a barcode', error);
      stopCamera(this.stream());
      this.problem.set(describeScanError(error));
    }
  }

  async #readUntilFound(
    stream: MediaStream,
    read: BarcodeReader,
  ): Promise<ScannedBarcode | undefined> {
    while (!this.#destroyed) {
      // Unplugged, or taken away by the browser: the video would freeze without a word.
      if (!stream.active) throw new DOMException('Camera stopped', NO_CAMERA);
      const frame = this.#grabFrame();
      const barcode = frame && (await read(frame));
      if (barcode && !this.#destroyed) return barcode;
      await new Promise((resolve) => setTimeout(resolve, FRAME_PAUSE_MS));
    }
    return undefined;
  }

  /** The centred square that the dialog shows; nothing while the video has no image yet. */
  #grabFrame(): HTMLCanvasElement | undefined {
    const video = this.video()?.nativeElement;
    if (!video || video.readyState < HTMLMediaElement.HAVE_CURRENT_DATA) {
      return undefined;
    }
    const { videoWidth, videoHeight } = video;
    const frame = this.#frame;
    const size = Math.min(videoWidth, videoHeight);
    frame.width = size;
    frame.height = size;
    // The canvas cuts off what falls outside the square.
    frame
      .getContext('2d', { willReadFrequently: true })
      ?.drawImage(video, (size - videoWidth) / 2, (size - videoHeight) / 2);
    return frame;
  }
}
