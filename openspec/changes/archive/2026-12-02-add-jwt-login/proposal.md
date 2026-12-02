# Proposal

## Why

Since CC-17 an account becomes `ACTIVE` once its e-mail address is verified, but nobody can log in yet. Per-user cards (CC-19), the Angular login screens (CC-20) and password reset (CC-21) all need a way to prove who is calling the API. Issue #18 (CC-18).

## What Changes

- Add `POST /api/auth/login` with `email` and `password`. For an active account with the right password it returns a short-lived **access token** (a signed JWT, 15 minutes) in the body and sets a **refresh token** in an `HttpOnly` cookie. Any failure (unknown e-mail, wrong password, not yet verified) gives the same `401`.
- Add `POST /api/auth/refresh`: exchanges the refresh-token cookie for a new access token and a new refresh token (**rotation**). Using a refresh token that was already exchanged revokes the whole login session.
- Add `POST /api/auth/logout`: revokes the login session of the cookie's refresh token and clears the cookie.
- Add `GET /api/auth/me`, which returns the logged-in user's `id` and `email`. It is the first endpoint that needs an access token, so the token check can be used and tested; CC-20 will use it to restore a session.
- Replace the permit-all `SecurityFilterChain` with a stateless chain that validates bearer JWTs (Spring Security OAuth2 resource server). Requests without a valid token get `401` as a problem response. Signing uses RS256 with the application's own RSA key pair from configuration; when none is configured (local development, tests) the API generates one at startup.
- Refresh tokens are random, valid for 7 days and stored only as a hash.
- Extend `libs/api-contract/openapi.yaml` with the four operations, the bearer security scheme and their schemas.
- **Not changed yet (decision for this change):** the card API, Swagger UI and `/api/health` stay reachable without logging in, so the web app keeps working until it has a login screen. CC-19 protects the card API when cards belong to users.
- Out of scope: the Angular login (CC-20), password reset (CC-21), rate limiting and lockout (CC-22).

## Capabilities

### New Capabilities

- `user-authentication`: logging in, the access and refresh tokens, refresh with rotation and reuse detection, logout, the current-user endpoint and how the API rejects unauthenticated requests.

### Modified Capabilities

(none; `user-registration-api`'s "Existing endpoints stay reachable" still holds, since only the new `/api/auth/me` needs a token)

## Impact

- `apps/api`: dependency `spring-boot-starter-security-oauth2-resource-server`; new `SecurityConfig` chain, JWT key setup, token service, migration `V8__create_refresh_token.sql`, refresh-token entity and repository, new operations in `AuthController`, a 401 problem entry point. The token generator from CC-17 is shared with refresh tokens.
- `libs/api-contract`: four operations, a `bearerAuth` security scheme, `LoginRequest` and `AccessTokenResponse`; the generated Java interfaces and TypeScript client pick them up.
- Configuration: optional RSA key locations, the refresh cookie's `Secure` flag (off in the `local` profile, so `http://localhost` works in every browser).
- Default profile: no database, so no login endpoints (like registration); the filter chain and token check still start with a generated key.
