# Design

## Context

`CardForm` is dumb and owns its field values in a `linkedSignal`; `CardFormPage` is the smart container. `ConfirmDialog` shows the house pattern for a native modal `<dialog>`.

Browser support decides the approach. `BarcodeDetector` is on by default in Chrome on Android; Chrome on desktop has it only on macOS and ChromeOS, Safari (including iOS) only behind a preference, and Firefox not at all. The set of formats also differs per platform.

## Goals / Non-Goals

**Goals:**
- One reading path for every browser, so the fallback differs only in who decodes a frame.
- No cost for people who never scan.

**Non-Goals:**
- Camera controls (torch, zoom, choosing a camera) and scanning from a file.
- Moving decoding to a web worker.

## Decisions

**`@zxing/library`, not `@zxing/browser` or `zxing-wasm`.** The issue names zxing-js. `@zxing/browser` adds its own camera and video loop, which we need ourselves for the native detector. `zxing-wasm` decodes better, but brings a WebAssembly file to host and a CSP exception. The decoder is loaded with a dynamic `import()` from its own file, so it is a separate chunk.

**Use the native detector only when it supports all five types.** `getSupportedFormats()` decides. A detector that lacks UPC-A would report such a card as EAN-13, so partial support counts as none.

**A reader is a function: `(frame: HTMLCanvasElement) => Promise<ScannedBarcode | undefined>`.** `createBarcodeReader()` returns the native or the zxing one. The scanner does not know which it has.

**Call zxing's QR and bar decoders directly, not its `MultiFormatReader`.** In this version `MultiFormatReader` logs a warning with a stack trace for every frame without a barcode. Calling the two decoders also allows two attempts for QR codes: with a local black point (shadows) and with a global one (camera noise). A noisy QR code in the browser test was only readable with the second.

**Read a centred square of the video.** Each frame is copied to a square canvas as large as the video's short side, and the dialog shows the same square (`aspect-ratio: 1`, `object-fit: cover`). What the user sees is what is read. For a card that is held upright, the bar decoder gets a second attempt on the frame with rows and columns swapped; zxing-js can rotate a canvas itself, but for some sizes (480x480) it then reads the rows shifted.

**The scanner exists only while it is open.** The page renders `<app-barcode-scanner>` inside an `@if`; creating it starts the camera, destroying it stops the camera. Its one output, `closed`, carries the barcode or nothing. It closes the native dialog before it emits, so the browser returns focus to the button.

**Passing the result to the form.** The page passes `scanned` to `CardForm`. The form's `linkedSignal` takes both `value` and `scanned` as its source: a new `value` resets the form, a new `scanned` is merged over what was typed. Each scan is a new object, so scanning the same card twice works.

**The loop waits between frames** (150 ms after each read), so decoding on the main thread leaves room for the UI.

## Risks / Trade-offs

- [zxing-js is weaker than a native decoder on blurred or small codes] → ask for a 1920x1080 image; typing stays available. `zxing-wasm` can replace it behind the same function type.
- [Real devices cannot be tested in CI] → unit tests with real decoder and generated barcodes, a Chromium run with a fake camera (all five types, noisy, tilted and upright), and a manual check on an iPhone and an Android phone before merging.
- [The camera needs HTTPS] → documented in the README; `localhost` works for desktop development.
