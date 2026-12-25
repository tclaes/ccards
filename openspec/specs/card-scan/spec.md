# card-scan Specification

## Purpose

Lets the user fill in a card's number and barcode type by pointing the device's camera at the card, instead of typing them.

## Requirements

### Requirement: Scan from the card form
The card form SHALL offer a "Scan barcode" action, both when adding and when editing a card, that opens a dialog showing the live camera image. It SHALL prefer the rear camera.

#### Scenario: Open the scanner
- **WHEN** the user selects "Scan barcode" and allows the camera
- **THEN** a dialog shows the live image of the rear camera, playing inside the page

#### Scenario: Device without a rear camera
- **WHEN** the device only has a front camera or a webcam
- **THEN** that camera is used

### Requirement: Scanned barcode fills the form
When a supported barcode is recognised, the web app SHALL close the scanner and put the number and the barcode type in the form, leaving the other fields as they are. It SHALL NOT save the card by itself.

#### Scenario: Barcode recognised
- **WHEN** the camera sees an EAN-13 barcode with the number `4006381333931`
- **THEN** the dialog closes, the card number is `4006381333931` and the barcode type is EAN-13

#### Scenario: Typed values are kept
- **WHEN** the user typed a name and a store and then scans a barcode
- **THEN** the name and store are unchanged and no request is sent

#### Scenario: Scanning again
- **WHEN** the user changes the scanned number by hand and scans the same card again
- **THEN** the card number is the scanned number again

#### Scenario: Scanned value is validated
- **WHEN** a scanned QR code holds more than 100 characters and the user saves
- **THEN** the card number field shows its maximum-length error and no request is sent

### Requirement: Supported barcode types
The scanner SHALL recognise Code 128, EAN-13, EAN-8, UPC-A and QR code, on iOS Safari and Android Chrome alike, also when the browser has no barcode detection of its own. It SHALL keep looking while it sees no supported barcode.

#### Scenario: Browser without barcode detection
- **WHEN** the browser has no barcode detection, or its detection lacks one of the five types
- **THEN** the scanner still recognises all five types

#### Scenario: UPC-A keeps its own type
- **WHEN** the camera sees a UPC-A barcode with the number `036000291452`
- **THEN** the card number has 12 digits and the barcode type is UPC-A

#### Scenario: Nothing recognised
- **WHEN** no supported barcode is in view
- **THEN** the scanner stays open and keeps looking until the user cancels

### Requirement: Camera problems are explained
When the camera cannot be used, the dialog SHALL say why and that the number can be typed instead, and SHALL leave the form as it was.

#### Scenario: Permission refused
- **WHEN** the user or the browser refuses access to the camera
- **THEN** the dialog says that access to the camera is needed and can be allowed in the browser settings

#### Scenario: No camera
- **WHEN** the device has no camera, or the page is not served over a secure connection
- **THEN** the dialog says that no camera is available

#### Scenario: Camera stops while scanning
- **WHEN** the camera is disconnected or taken away while the scanner is open
- **THEN** the dialog says that no camera is available

#### Scenario: Another failure
- **WHEN** the camera is in use by another app or the scanner fails to load
- **THEN** the dialog says that the scanner could not be started

### Requirement: Camera is on only while scanning
The web app SHALL turn the camera off as soon as the scanner closes, for whatever reason, and SHALL process the camera image on the device only.

#### Scenario: Cancelled
- **WHEN** the user cancels the dialog with the button or Escape
- **THEN** the camera is turned off, the form is unchanged and focus returns to "Scan barcode"

#### Scenario: Closed before the camera started
- **WHEN** the user cancels while the browser still asks for permission, and then allows the camera
- **THEN** the camera is turned off immediately

#### Scenario: Images stay on the device
- **WHEN** the scanner is open
- **THEN** no camera image is sent to a server or stored
