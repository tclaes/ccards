# Tasks

## 1. Contract

- [x] 1.1 In `libs/api-contract/openapi.yaml`, add `security: [bearerAuth: []]` and a `401` (`#/components/responses/Unauthorized`) response to every operation under `/api/cards`; verify `npx nx build api-client` (or the web build) and `./mvnw -q compile` in `apps/api` still generate

## 2. Database

- [x] 2.1 Add `V9__assign_cards_to_first_user.sql` (design decision 3)
- [x] 2.2 Extend `FlywayMigrationTests`: placeholder cards go to the earliest user and others are untouched; with no users the cards keep the placeholder owner

## 3. API

- [x] 3.1 `SecurityConfig`: `/api/cards` and `/api/cards/**` require authentication; update the class comment
- [x] 3.2 `LoyaltyCardRepository`: `findByIdAndOwnerId`, `findAllByOwnerId(UUID, Pageable)`, owner condition in `recordUse` and `setFavorite`; drop the unused `findAllByOwnerId(UUID)` list method if nothing uses it; update `LoyaltyCardRepositoryTests`
- [x] 3.3 `CardService`: every method takes the owner id and uses only the owner-scoped repository methods; remove `ccards.default-owner-id` (service and `application.yml`); update `CardServiceTests`
- [x] 3.4 Add `CurrentUser` in `controller` (reads the `sub` of the authenticated user); `CardController` passes it to every service call, `AuthController.getCurrentUser` uses it too
- [x] 3.5 Update `CardControllerTests`, `CardWriteControllerTests`, `CardBarcodeControllerTests` to run as a logged-in user (`@WithMockUser`), and add a 401-without-token test
- [x] 3.6 Update `CardApiTests` to send a token minted with `JwtEncoder`; `LoginApiTests` and `FlywayMigrationTests` follow the new rules

## 4. Two-user integration test

- [x] 4.1 Add `CardOwnershipApiTests` (Testcontainers): users A and B; B's list holds only B's cards; B gets 404 on get, patch, delete, usage, favorite, unfavorite and barcode of A's card, and A's card is unchanged afterwards; 401 without a token; `ownerId` in the create body is ignored

## 5. Web

- [x] 5.1 `CheckoutPage` loads the barcode as a blob through the API client and passes an object URL to `CheckoutBarcode`; revoke it on change and destroy; failures show the existing barcode error state
- [x] 5.2 Unit tests: the barcode request goes through `HttpClient` as a blob (so the interceptor applies), the object URL is revoked on destroy, a failed load shows the error state without a toast

## 6. Docs and checks

- [x] 6.1 README: card sections say a token is needed and cards belong to the logged-in user; curl examples log in first; remove "until CC-19" notes; describe V9. `ARCHITECTURE.md`: `CurrentUser` and the card routes in the security bullet
- [x] 6.2 `npx nx run-many -t lint test build` green (Testcontainers tests run in CI if Docker is missing locally)
