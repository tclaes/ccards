# Design

## Context

See proposal.md for why. Today `SecurityConfig` only protects `/api/auth/me`; everything else is `permitAll`. The JWT resource server already turns a valid token into a `JwtAuthenticationToken` whose `sub` is the user id. `CardService` stamps every new card with `ccards.default-owner-id` and looks cards up by id only. `LoyaltyCardRepository.findAllByOwnerId` exists but is unused. Controllers implement interfaces generated from `openapi.yaml` (`interfaceOnly`), so their method signatures are fixed by the contract. The checkout page shows the barcode with `<img src="/api/cards/{id}/barcode">`, which the browser fetches without the `Authorization` header.

## Goals / Non-Goals

**Goals:** cards scoped to their owner in every card operation; 401 without a token; existing cards kept and handed to the first user.

**Non-Goals:** sharing and households (CC-29, CC-30); admin access to other users' cards (`ADMIN` gets no extra rights here); a foreign key from `loyalty_card.owner_id` to `users` (left out on purpose in V2 so sharing is not tied to one owner relation); deleting a user's cards when the user is deleted (users cannot be deleted yet).

## Decisions

### 1. Authentication on the URL, ownership in the query

`SecurityConfig` adds `requestMatchers("/api/cards", "/api/cards/**").authenticated()`. The ownership check lives in the data access: every repository call that reads or changes a card takes the owner id (`findByIdAndOwnerId`, `findAllByOwnerId(ownerId, pageable)`, and `and c.ownerId = :ownerId` in the `recordUse` and `setFavorite` bulk updates). A card of another user is then simply not found, and `CardNotFoundException` gives the existing 404.

*Alternative: `@PreAuthorize` with an ownership expression* (the issue's learning goal). It needs a second lookup per call or a custom permission evaluator, and it naturally gives 403, which reveals that the id exists. Filtering in the query is one round trip, cannot be forgotten on a new read path that uses the same repository methods, and gives 404. Method security is not enabled in this change (YAGNI); it fits later for role rules (for example an admin-only endpoint).

### 2. Reading the current user: a small `CurrentUser` helper in `controller`

`@AuthenticationPrincipal Jwt jwt` needs a parameter on the handler method, but the controller overrides generated interface methods and cannot add one. A package-private `CurrentUser.id()` in the `controller` package reads the authentication from Spring Security's `SecurityContextHolder` and returns the `sub` as a `UUID`. `AuthController.getCurrentUser` already read the context inline; it now uses the same helper. A static helper rather than an injected bean keeps the `@WebMvcTest` slices unchanged; tests set the user with `@WithMockUser`. `CardController` calls it and passes the owner id to `CardService` as an explicit argument, so the service stays free of HTTP and security types and is easy to test.

*Alternative: the generator's `x-spring-provide-args` vendor extension* to add `@AuthenticationPrincipal Jwt jwt` to the generated signatures. It writes Java annotations into the language-neutral contract that the TypeScript client is also generated from. *Alternative: read the context in `CardService`*: hides a dependency on a global inside business code, against CODING_STYLES (no statics/globals in business code).

The route rule guarantees an authenticated user on every card request, so `CurrentUser` does not handle a missing one: that would be a programming error, not a client error.

### 3. Migration V9: placeholder cards to the earliest active user

```sql
update loyalty_card
set owner_id = (select id from users where status = 'ACTIVE' order by created_at, id limit 1)
where owner_id = '00000000-0000-0000-0000-000000000001'
  and exists (select 1 from users where status = 'ACTIVE');
```

"First user" is the earliest `created_at` among `ACTIVE` users (id as tie-breaker). An unverified sign-up is skipped: anyone can register an address they do not own, so the first account is not necessarily the owner of the cards. With no active user the statement changes nothing. This is a one-off data move; it is not repeated for cards created later, because after this change no code writes the placeholder any more. `ccards.default-owner-id` is removed from `application.yml`.

### 4. Barcode in the web app: fetch as a blob

`CheckoutPage` (smart) loads the barcode through the generated `CardsService` / `HttpClient` with `responseType: 'blob'`, so `authInterceptor` adds the token and refreshes once on 401. It turns the blob into an object URL (`URL.createObjectURL`), passes it to `CheckoutBarcode` (dumb, unchanged input `src`), and revokes the URL when the card changes or the page is destroyed. A failed load shows the existing "barcode could not be shown" state.

*Alternative: token in the query string* (`?access_token=`) leaks tokens into logs and history. *Alternative: a cookie for card requests* would bring back CSRF concerns the stateless design avoids.

## Risks / Trade-offs

- [Existing clients without a token break] → Only the web app and README curl examples use the API; the web app already sends tokens on `/api/` calls. README examples get a login step.
- [Cards created while the placeholder existed but no user registered stay invisible] → Acceptable for a dev-only database; documented in README. They can be reassigned by hand with one `update`.
- [A future card query forgets the owner] → All card access goes through `CardService`, which only has owner-scoped repository methods to call; `findById`/`findAll` from `JpaRepository` stay available, so the two-user integration test covers every endpoint.
- [Object URLs leak memory] → Revoke on change and on destroy; covered by a unit test.

## Migration Plan

Deploy is local only (no hosting yet, CC-37). Start the API with the `local` profile: Flyway applies V9 on startup. Rollback: revert the code. The old code ignores owners, so it serves every user's cards to anyone again: do not let it serve requests from other people. Cards it creates get the placeholder owner, and V9 does not run again after a re-upgrade; reassign them with the `update` from the README section "Cards per user".
