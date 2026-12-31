# Spec Delta

## ADDED Requirements

### Requirement: The list can be limited to one category
`GET /api/cards` SHALL accept an optional `category` with a category id and then return only the user's cards in that category. Sorting, favourites first, paging and the totals SHALL apply to the limited list.

#### Scenario: Filter
- **WHEN** a user has two cards in "Supermarket" and one in "Travel" and requests `?category={id of Supermarket}`
- **THEN** `content` holds the two supermarket cards and `totalElements` is 2

#### Scenario: Together with an order
- **WHEN** the client adds `sort=mostUsed` to the filter
- **THEN** the cards of the category are ordered as they would be without the filter

#### Scenario: Unknown category or one of another user
- **WHEN** `category` is a well-formed id that is unknown or belongs to another user
- **THEN** the response is 200 with an empty `content`

#### Scenario: Malformed id
- **WHEN** a client requests `?category=abc`
- **THEN** the response is 400 in the problem format

### Requirement: The number of queries does not grow with the list
Listing cards with their categories SHALL take the same number of database queries however many cards or categories the page holds.

#### Scenario: Many categories
- **WHEN** a page with one card is listed and then a page with ten cards in ten categories
- **THEN** both take the same number of queries

## MODIFIED Requirements

### Requirement: A card is represented without internal fields
A card in a response SHALL contain `id`, `name`, `store`, `cardNumber`, `barcodeType`, `color`, `note`, `category`, `favorite`, `createdAt` and `updatedAt`. `category` holds the `id` and `name` of the card's category. The response SHALL NOT contain the owner id or any other storage detail.

#### Scenario: Card fields
- **WHEN** a client fetches a card that has a color, a note and a category
- **THEN** the body contains all of the listed fields with the stored values and `barcodeType` is one of `CODE_128`, `EAN_13`, `EAN_8`, `UPC_A`, `QR_CODE`

#### Scenario: Optional fields absent
- **WHEN** a client fetches a card that has no color, no note and no category
- **THEN** the response is 200 and `color`, `note` and `category` are null or omitted

#### Scenario: Owner is not exposed
- **WHEN** a client fetches or lists any card
- **THEN** the body contains no `ownerId` field
