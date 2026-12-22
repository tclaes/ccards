# Proposal

## Why

Typing a 13-digit number from a plastic card is slow and easy to get wrong, and most people do not know which barcode type their card uses. Reading both from the card with the phone's camera removes that step. Issue #15 (CC-15).

## What Changes

- Add a "Scan barcode" action to the card form (add and edit). It opens a dialog with the live image of the rear camera.
- The first supported barcode in view fills in the card number and the barcode type and closes the dialog. Everything else typed in the form stays; nothing is saved until the user presses Save.
- Recognise the five types the app can store: Code 128, EAN-13, EAN-8, UPC-A and QR code. Use the browser's own barcode detection where it handles all five, and a JavaScript decoder (zxing-js) everywhere else, including iOS Safari. The decoder is only downloaded when it is needed.
- Explain what to do when the camera is refused, missing or in use; typing the number keeps working.
- Out of scope: scanning from a photo, a torch or camera switch, other barcode types (Code 39, ITF, ...), guessing the store from the number, and offline use.

## Capabilities

### New Capabilities

- `card-scan`: reading a card's number and barcode type with the camera and handing them to the card form, including camera permission, failures and privacy.

### Modified Capabilities

None. The card form's own requirements (validation, saving) do not change; a scanned number is validated like a typed one.

## Impact

- `apps/web`: a new `features/cards/card-scan` folder, the scan action in `CardForm` and `CardFormPage`.
- New dependency `@zxing/library` (Apache-2.0), in a lazy chunk so the initial bundle does not grow.
- No API or contract change.
- The camera needs a secure context (HTTPS or `localhost`), and a `Permissions-Policy` header, if one is added later, must allow `camera=(self)`.
