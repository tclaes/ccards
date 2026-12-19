# Tasks

## 1. Contract

- [ ] 1.1 In `libs/api-contract/openapi.yaml`, add `security: [bearerAuth: []]` and a `401` (`#/components/responses/Unauthorized`) response to every operation under `/api/cards`; verify `npx nx build api-client` (or the web build) and `./mvnw -q compile` in `apps/api` still generate

## 2. Database

- [ ] 2.1 Add `V9__assign_cards_to_first_user.sql` (design decision 3)
- [ ] 2.2 Extend `FlywayMigrationTests`: placeholder cards go to the earliest user and others are untouched; with no users the cards keep the placeholder owner

## 3. API

- [ ] 3.1 `SecurityConfig`: `/api/cards` and `/api/cards/**` require authentication; update the class comment
- [ ] 3.2 `LoyaltyCardRepository`: `findByIdAndOwnerId`, `findAllByOwnerId(UUID, Pageable)`, owner condition in `recordUse` and `setFavorite`; drop the unused `findAllByOwnerId(UUID)` list method if nothing uses it; update `LoyaltyCardRepositoryTests`
- [ ] 3.3 `CardService`: every method takes the owner id and uses only the owner-scoped repository methods; remove `ccards.default-owner-id` (service and `application.yml`); update `CardServiceTests`
- [ ] 3.4 Add `CurrentUser` in `controller` (reads the `sub` of the `JwtAuthenticationToken`); `CardController` passes it to every service call; unit test for `CurrentUser`
- [ ] 3.5 Update `CardControllerTests`, `CardWriteControllerTests`, `CardBarcodeControllerTests` to send a JWT (`SecurityMockMvcRequestPostProcessors.jwt()`), and add a 401-without-token test
- [ ] 3.6 Update `CardApiTests` to log in (or mint a token with `JwtEncoder`) and send it

## 4. Two-user integration test

- [ ] 4.1 Add `CardOwnershipApiTests` (Testcontainers): users A and B; B's list holds only B's cards; B gets 404 on get, patch, delete, usage, favorite, unfavorite and barcode of A's card, and A's card is unchanged afterwards; 401 without a token; `ownerId` in the create body is ignored

## 5. Web

- [ ] 5.1 `CheckoutPage` loads the barcode as a blob through the API client and passes an object URL to `CheckoutBarcode`; revoke it on change and destroy; failures show the existing barcode error state
- [ ] 5.2 Unit tests: the barcode request goes through `HttpClient` (so the interceptor applies), the object URL is revoked on destroy, a failed load shows the error state

## 6. Docs and checks

- [ ] 6.1 README: card sections say a token is needed and cards belong to the logged-in user; curl examples log in first; remove "until CC-19" notes; describe V9. `ARCHITECTURE.md`: `CurrentUser` and the card routes in the security bullet
- [ ] 6.2 `npx nx run-many -t lint test build` green (Testcontainers tests run in CI if Docker is missing locally)
