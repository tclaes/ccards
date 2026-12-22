# Spec Delta

## MODIFIED Requirements

### Requirement: Full-screen barcode
The web app SHALL provide a checkout page at `/cards/:id` that shows the card's barcode large on a white frame, the card number readable below it, and the card name. The barcode image SHALL be requested with the user's access token, like every other card call. The page SHALL offer a way back to the card overview.

#### Scenario: Barcode is shown
- **WHEN** the user opens the checkout page of an existing card
- **THEN** the card's barcode is shown on a white frame with the card number readable beneath it

#### Scenario: Frame stays white in dark mode
- **WHEN** the app is in dark mode and the checkout page is open
- **THEN** the barcode is still shown on a white background so it can be scanned

#### Scenario: Back to the overview
- **WHEN** the user selects the back link
- **THEN** the card overview is shown

#### Scenario: Barcode needs the login
- **WHEN** the logged-in user opens the checkout page of their card
- **THEN** the barcode request carries the user's access token and the barcode is shown
