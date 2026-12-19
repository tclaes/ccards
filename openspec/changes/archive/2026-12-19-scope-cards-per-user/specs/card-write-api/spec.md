# Spec Delta

## MODIFIED Requirements

### Requirement: Create a card
The API SHALL accept `POST /api/cards` with `name`, `store`, `cardNumber`, `barcodeType` and optional `color` and `note`, store the card with the logged-in user as owner and respond 201 with the stored card (including `id` and `version`) and a `Location` header pointing to `/api/cards/{id}`.

#### Scenario: Valid card
- **WHEN** a client posts a card with all required fields and a valid number for its barcode type
- **THEN** the response is 201, the body contains the generated `id` and `version`, and `Location` ends with `/api/cards/{id}`

#### Scenario: Missing required fields
- **WHEN** a client posts a card without `name` and without `store`
- **THEN** the response is 400 and `errors` contains an entry for each of the two fields

#### Scenario: Field too long
- **WHEN** a client posts a `name` longer than 100 characters
- **THEN** the response is 400 and `errors` names `name`

#### Scenario: Owner cannot be chosen by the client
- **WHEN** a client includes an `ownerId` in the request body
- **THEN** the field is ignored and the card is stored with the logged-in user as owner
