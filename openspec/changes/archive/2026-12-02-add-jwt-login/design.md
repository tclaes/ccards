# Design

## Context

- `SecurityConfig` builds a stateless chain that permits every request, with CSRF, HTTP Basic and form login off, and holds the BCrypt `PasswordEncoder`. `UserAccountDetailsService` loads a user by e-mail and enables only `ACTIVE` users (CC-16, CC-17).
- CC-17 added `VerificationTokens` (256-bit `SecureRandom` token, SHA-256 hex hash), a `Clock` bean and the pattern "user beans exist only with `spring.datasource.url`".
- The web app reaches the API through the dev-server proxy (`/api` → `localhost:8080`), so in development the browser sees one origin.
- Errors are RFC 9457 problem details from `GlobalExceptionHandler`; Spring Security failures happen in filters, before MVC, so they need their own entry point to use that format.

## Goals / Non-Goals

**Goals:**
- Learn the resource-server setup the issue asks for: a `SecurityFilterChain` with a JWT decoder on our own key, stateless sessions.
- Refresh tokens that a thief cannot replay unnoticed, and that are worthless if the database leaks.
- No secrets in the repository.

**Non-Goals:**
- Protecting the card API (CC-19), the Angular side (CC-20), account lockout or rate limits (CC-22), key rotation, an absolute session lifetime beyond the 7-day sliding refresh.

## Decisions

**Spring Security's own JWT support, no third-party JWT library.** `spring-boot-starter-security-oauth2-resource-server` (the Boot 4 name; `spring-boot-starter-oauth2-resource-server` is deprecated) brings Nimbus. A `JwtDecoder` (`NimbusJwtDecoder.withPublicKey`) validates incoming tokens in `oauth2ResourceServer(jwt)`, and a `JwtEncoder` (`NimbusJwtEncoder` over the same RSA key as a JWK) signs new ones. *Alternative:* jjwt — another dependency for what the framework already does.

**RS256 with the application's own key pair (user decision).** `ccards.jwt.public-key` and `ccards.jwt.private-key` take PEM resource locations (`file:` or `classpath:`); Boot converts them to `RSAPublicKey` / `RSAPrivateKey`. When neither is set, a `JwtKeyConfig` bean generates a 2048-bit pair at startup and logs a warning that tokens will not survive a restart. That covers local development and tests without committing a private key (GitGuardian runs on every PR). Setting only one of the two is a startup error. *Alternative:* HS256 with a shared secret — simpler, but anyone who can verify can also sign.

**Claims.** `iss` `ccards`, `sub` the user id, `iat`, `exp` (15 minutes, from the `Clock` bean), `roles` (`["USER"]`). A `JwtAuthenticationConverter` maps `roles` to `ROLE_*` authorities, so CC-19 can use `hasRole`. The e-mail is not in the token: `/api/auth/me` reads it from the database, so a changed address is never stale.

**Login uses an `AuthenticationManager` with a `DaoAuthenticationProvider`** over the existing `UserAccountDetailsService` and `PasswordEncoder`. It already runs a dummy BCrypt check for unknown users, which keeps the response time of unknown and known e-mails alike. Every `AuthenticationException` (bad credentials, disabled, not found) becomes one `InvalidCredentialsException` → 401 "Invalid e-mail or password." The e-mail is normalised with `EmailAddresses.normalise` first. The success path then loads the `User` once more to get its id and roles for the token.

**Refresh tokens: one table, families, used-at marks.** `V8__create_refresh_token.sql`: `refresh_token (id uuid pk, user_id uuid not null references users on delete cascade, family_id uuid not null, token_hash varchar(64) not null unique, expires_at timestamptz not null, used_at timestamptz null, created_at timestamptz not null)`, index on `family_id`. A login starts a new family. Refresh looks the hash up:
- no row or expired → 401;
- `used_at` set → reuse: delete the whole family → 401;
- user not `ACTIVE` → delete the family → 401;
- otherwise set `used_at`, insert a new token in the same family, issue a new access token.
Logout deletes the family of the presented token (if any). The token generator and hash from CC-17 move from `VerificationTokens` into a shared `SecureTokens` helper (second use). *Alternative:* delete instead of mark on use — then a replayed token is indistinguishable from an unknown one and reuse cannot be detected.

**Concurrent refreshes of the same token.** The row is read with `PESSIMISTIC_WRITE` (`@Lock` on `findByTokenHash`), so two requests racing with one token are serialised: the first rotates it, the second sees `used_at` and revokes the family. That is the safe outcome; a client that refreshes twice at once has to log in again.

**Cookie.** `ResponseCookie` named `ccards_refresh`, `HttpOnly`, `SameSite=Strict`, `Path=/api/auth`, `Max-Age` 7 days, `Secure` from `ccards.auth.cookie-secure` (default `true`, `false` in `application-local.yml` because Safari drops `Secure` cookies on `http://localhost`). Clearing sends the same cookie with `Max-Age=0`. The controller reads it with `@CookieValue(required = false)`; the contract declares it as a cookie parameter. *CSRF:* refresh and logout act on a cookie, but `SameSite=Strict` keeps the browser from sending it on any cross-site request, and the path keeps it off every other endpoint, so CSRF tokens are not needed. The decision is written down in `SecurityConfig`.

**Filter chain.** Stateless, CSRF off, Basic and form login off, `oauth2ResourceServer(jwt)`. Rules: `/api/auth/me` → `authenticated()`; everything else → `permitAll()` until CC-19. An `AuthenticationEntryPoint` writes a 401 `application/problem+json` body (same shape as `GlobalExceptionHandler`) and keeps `BearerTokenAuthenticationEntryPoint`'s `WWW-Authenticate` header by delegating to it first. Note: the bearer filter runs for every request, so a request that sends an *invalid* token to a public endpoint gets 401 too; a request without a token is unaffected.

**Where code lives.** `security`: `SecurityConfig`, `JwtKeyConfig`, the entry point. `service`: `AuthenticationService` (login, refresh, logout; returns a small `IssuedTokens` record with the access token, its lifetime and the raw refresh token), `AccessTokenIssuer` (wraps `JwtEncoder`), `SecureTokens`. `repository`: `RefreshToken`, `RefreshTokenRepository`. `controller`: `AuthController` maps to the generated DTOs and sets or clears the cookie. Per `docs/ARCHITECTURE.md`, services do not depend on `security`; `AuthenticationService` takes the `AuthenticationManager` and `JwtEncoder` beans, which are Spring Security types, not our package. The architecture doc is updated to say so.

## Risks / Trade-offs

- [Generated keys make every restart log everyone out locally] → Accepted for development; the warning says how to configure fixed keys. Production keys come with CC-37.
- [A stolen access token works for up to 15 minutes] → Short lifetime; no revocation list (stateless by design).
- [Brute-forcing passwords] → BCrypt slows each attempt; rate limiting and lockout are CC-22.
- [An invalid token on a public endpoint now gives 401 instead of being ignored] → Only clients that send a broken token see it; the web app sends none yet. Documented.
- [Used refresh tokens stay in the table until their family is revoked or the user deleted] → Rows are small; a clean-up job can come with CC-22 or CC-37.

## Migration Plan

`V8` only adds a table. Existing behaviour stays: every current endpoint answers as before without a token. Rollback: revert the code; the table is harmless.
