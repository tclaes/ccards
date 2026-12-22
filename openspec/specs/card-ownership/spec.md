# card-ownership Specification

## Purpose

Decides who may access a loyalty card: the card API needs a logged-in user, every card belongs to exactly one user, and a user only sees and changes their own cards.

## Requirements

### Requirement: The card API needs an access token
Every card endpoint (`/api/cards` and every path below it) SHALL require a valid access token. A request without one, or with an invalid or expired one, SHALL get `401` with `WWW-Authenticate: Bearer` in the problem format.

#### Scenario: Listing without a token
- **WHEN** a client without a token lists cards
- **THEN** the response is 401 with `WWW-Authenticate: Bearer` and a problem body

#### Scenario: Barcode without a token
- **WHEN** a client without a token fetches a card's barcode
- **THEN** the response is 401

#### Scenario: Expired token
- **WHEN** a client sends an expired access token to any card endpoint
- **THEN** the response is 401

### Requirement: A new card belongs to the logged-in user
When a card is created, its owner SHALL be the user the access token belongs to. A client SHALL NOT be able to choose another owner.

#### Scenario: Owner from the token
- **WHEN** a logged-in user creates a card
- **THEN** the card is stored with that user as owner

#### Scenario: Owner in the body is ignored
- **WHEN** a logged-in user creates a card with an `ownerId` of another user in the body
- **THEN** the card is stored with the logged-in user as owner

### Requirement: A user only sees their own cards
Listing cards SHALL return only the cards the logged-in user owns. Paging totals SHALL count only those cards.

#### Scenario: Two users list
- **WHEN** user A owns two cards, user B owns one, and user B lists cards
- **THEN** the page holds only B's card and `totalElements` is 1

### Requirement: Another user's card does not exist for you
Reading, updating, deleting, registering a use, marking or unmarking as favorite and fetching the barcode of a card the logged-in user does not own SHALL answer `404`, exactly as for an unknown id, and SHALL NOT change the card.

#### Scenario: Read another user's card
- **WHEN** user B fetches a card that user A owns
- **THEN** the response is 404 in the same problem format as for an unknown id

#### Scenario: Change another user's card
- **WHEN** user B patches, deletes, registers a use of, or marks as favorite a card that user A owns
- **THEN** each response is 404 and the card is unchanged when user A reads it

#### Scenario: Barcode of another user's card
- **WHEN** user B fetches the barcode of a card that user A owns
- **THEN** the response is 404

### Requirement: Existing cards move to the first active user
A database migration SHALL give every card that still has the placeholder owner `00000000-0000-0000-0000-000000000001` to the `ACTIVE` user with the earliest `created_at`. Unverified users SHALL NOT receive them. When no active user exists, the cards SHALL keep the placeholder owner, and no user sees them.

#### Scenario: Cards created before login existed
- **WHEN** the migration runs on a database with placeholder-owned cards, an unverified user who registered first, and two active users
- **THEN** every placeholder-owned card belongs to the earlier-registered active user, and cards of other owners are unchanged

#### Scenario: No active user yet
- **WHEN** the migration runs on a database with placeholder-owned cards and only an unverified user
- **THEN** the migration succeeds and the cards keep the placeholder owner
