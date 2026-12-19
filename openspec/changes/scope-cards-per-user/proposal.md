# Proposal

## Why

Login works (CC-18, CC-20), but the card API is still open: anyone, with or without an access token, can list, read, change and delete every card. The web app's route guards only hide the pages. Cards have an `ownerId`, but every card gets the same placeholder owner from `ccards.default-owner-id`. Issue #19 (CC-19) closes that gap, and per-user ownership is the base that sharing (CC-29, CC-30) builds on.

## What Changes

- **BREAKING** Every card endpoint (`/api/cards` and everything below it) needs a valid access token. Without one the API answers `401`, like `/api/auth/me` does today.
- A new card belongs to the logged-in user (the token's `sub`). The `ccards.default-owner-id` setting is removed.
- A user only sees and changes their own cards. Listing returns only their cards; reading, changing, using, (un)marking as favorite, deleting or fetching the barcode of another user's card answers `404`, the same as a card that does not exist, so the API does not reveal which ids exist (the issue allows 403 or 404; 404 is chosen for that reason).
- A Flyway migration gives every existing card that still has the placeholder owner to the first registered active user (earliest `created_at`, verified e-mail). With no active user yet, those cards keep the placeholder owner and nobody sees them.
- The contract marks every card operation with `bearerAuth` and documents the `401` response.
- The web app's checkout page loads the barcode image through the HTTP client (so the access token is sent) instead of a plain `<img src>`, which cannot send the `Authorization` header.
- An integration test with two users proves that one user cannot see or change the other's cards.

## Capabilities

### New Capabilities
- `card-ownership`: who may access a card: authentication on the card API, the owner of a new card, only-own-cards visibility, and moving existing cards to the first user.

### Modified Capabilities
- `user-authentication`: "Public endpoints stay public" no longer lists the card API.
- `card-write-api`: "Create a card" stores the card with the logged-in user as owner instead of a server-chosen placeholder.
- `checkout-view`: "Full-screen barcode" loads the barcode with the user's access token.

## Impact

- **API:** `SecurityConfig` (card routes require authentication), `CardController` and `CardService` (owner passed to every operation), `LoyaltyCardRepository` (owner-scoped queries), new migration `V9`, `application.yml` (remove `ccards.default-owner-id`).
- **Contract:** `libs/api-contract/openapi.yaml`, card operations get `security` and `401`.
- **Web:** `features/cards/checkout` loads the barcode as a blob. The other card calls already go through `authInterceptor`, which adds the token.
- **Tests:** card controller and API tests send a token; new two-user integration test; migration test for `V9`.
- **Docs:** README sections on cards, users and login; `ARCHITECTURE.md` (who reads the current user).
- Clients without a token (scripts, curl examples in the README) must log in first.
