# Tasks

## 1. Reading a barcode

- [x] 1.1 Add `@zxing/library` and `features/cards/card-scan` with the `ScannedBarcode` / `BarcodeReader` types, the zxing reader and the native reader; verify unit tests cover the mapping of the five types, "nothing found", and unexpected errors being rethrown
- [x] 1.2 Add `createBarcodeReader()` that uses the native detector only when it supports all five types; verify tests cover full, partial and no support, and that the zxing code ends up in a lazy chunk of the production build

## 2. Scanner dialog

- [x] 2.1 Add `BarcodeScanner`: dialog, rear camera preferred, square frame loop, `closed` output, messages for refused / missing / failing camera; verify tests cover a recognised barcode, cancelling, each message, and the camera being stopped on close and when permission arrives after closing

## 3. Card form

- [x] 3.1 Add the "Scan barcode" action to `CardForm`, merge a scan into the typed values, and wire the scanner in `CardFormPage`; verify tests cover filling number and type, keeping the other fields, scanning the same card twice, cancelling, and no request being sent
- [x] 3.2 Document scanning (decoders, secure context, trying it on a phone) in the README; verify `npm run format:check` passes

## 4. Integration check

- [x] 4.1 Scan a generated barcode of each type in Chromium with a fake camera, in the running app; verify number and type appear in the form
- [x] 4.2 Run `npx nx affected -t lint test build` and verify it passes

## Workflow follow-up

- Try the scanner on an iPhone (Safari) and an Android phone (Chrome) before merging.
- Run `/sentry-skills:code-simplifier` and then `/sentry-skills:code-review` on the changed files before merging (not available in cloud sessions; run them locally).
- Archive the change inside the pull request before it is merged.
