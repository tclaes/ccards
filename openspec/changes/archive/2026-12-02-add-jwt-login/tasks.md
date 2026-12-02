# Tasks

## 1. Contract

- [x] 1.1 Add to `libs/api-contract/openapi.yaml`: a `bearerAuth` HTTP bearer (JWT) security scheme; `POST /api/auth/login` (`login`, 200 `AccessTokenResponse` with a `Set-Cookie` header, 400, 401, 500); `POST /api/auth/refresh` (`refreshToken`, cookie parameter `ccards_refresh`, 200, 401, 500); `POST /api/auth/logout` (`logout`, optional cookie, 204, 500); `GET /api/auth/me` (`getCurrentUser`, `security: [bearerAuth]`, 200 `UserResponse`, 401, 500); schemas `LoginRequest` (`email`, `password`) and `AccessTokenResponse` (`accessToken`, `tokenType`, `expiresIn`); a shared `Unauthorized` response; verify `npx nx run api-contract:validate` passes and the generated `AuthApi` and web `AuthService` expose the four operations

## 2. Keys and tokens

- [x] 2.1 Add `spring-boot-starter-security-oauth2-resource-server` to `apps/api/pom.xml` and `JwtKeyConfig` in `security`: RSA keys from `ccards.jwt.public-key` / `ccards.jwt.private-key` (PEM resources), a generated 2048-bit pair with a warning when neither is set, a startup error when only one is set; `JwtEncoder` and `JwtDecoder` beans; verify tests cover a generated pair that signs and verifies, keys loaded from PEM test resources (generated in the test, not committed), and the half-configured error
- [x] 2.2 Rename `VerificationTokens` to `SecureTokens` (no behaviour change) and update `EmailVerificationService` and its tests; verify the existing verification tests still pass
- [x] 2.3 Add `AccessTokenIssuer` in `service` (claims `iss` `ccards`, `sub` user id, `roles`, `iat`, `exp` = now + 15 minutes from the `Clock`); verify a test decodes an issued token with the decoder and checks header `RS256`, every claim and the expiry, and that a token signed by another key is rejected

## 3. Refresh-token storage

- [x] 3.1 Add Flyway `V8__create_refresh_token.sql` and the `RefreshToken` entity and `RefreshTokenRepository` (find by hash with a pessimistic write lock, delete by family); verify repository tests on PostgreSQL cover a round trip, the unique hash, delete by family leaving other families, cascade on user delete, and `FlywayMigrationTests` expects version 8

## 4. Authentication service

- [x] 4.1 Add `AuthenticationService.login` (normalise e-mail, `AuthenticationManager` with a `DaoAuthenticationProvider` over `UserAccountDetailsService`, map every `AuthenticationException` to `InvalidCredentialsException`, start a family, issue tokens); verify service tests cover success, wrong password, unknown e-mail, a pending user, and an upper-case e-mail
- [x] 4.2 Add `refresh` (no row / expired / user not active → `InvalidRefreshTokenException`; `used_at` set → delete family, then throw; otherwise mark used and issue a new token in the same family) and `logout` (delete the presented token's family; nothing to do without a token); verify service tests with a fixed `Clock` cover rotation, expiry after 7 days, reuse revoking the newest token, another family surviving, a deactivated user, and logout

## 5. HTTP layer and security chain

- [x] 5.1 Replace the permit-all chain in `SecurityConfig`: stateless, CSRF/Basic/form login off with the CSRF reasoning in a comment, `oauth2ResourceServer(jwt)` with a `roles` → `ROLE_*` converter, `/api/auth/me` authenticated and everything else permitted, an `AuthenticationManager` bean, and a problem+json 401 entry point that keeps `WWW-Authenticate`; verify `CardApiTests`, `SwaggerUiTests`, `HealthEndpointTests` and `DefaultProfileTests` still pass unchanged
- [x] 5.2 Implement `login`, `refreshToken`, `logout` and `getCurrentUser` in `AuthController` with the `ccards_refresh` cookie (`HttpOnly`, `SameSite=Strict`, `Path=/api/auth`, 7 days, `Secure` from `ccards.auth.cookie-secure`, false in `application-local.yml`) and map `InvalidCredentialsException` / `InvalidRefreshTokenException` to 401 problems in `GlobalExceptionHandler` (the latter also clears the cookie); verify controller tests cover each status code, the cookie attributes, cookie clearing on 401 and logout, and no token in any body
- [x] 5.3 Add end-to-end tests against the Testcontainers database: register, verify (token from the mocked mail), log in, call `/api/auth/me`, refresh, replay the old refresh token and see the newest rejected, a second session surviving, logout, a pending user's login giving 401, `/api/auth/me` without and with a tampered token giving 401 with `WWW-Authenticate`, an expired access token giving 401, cards still 200 without a token, and no `JSESSIONID` anywhere

## 6. Docs and check

- [x] 6.1 Document login (flow, token lifetimes, cookie, reuse detection, key configuration and the generated-key warning, what stays public until CC-19) in the README section "Users and registration" and update the `security` and services rule in `docs/ARCHITECTURE.md`; verify the documented curl commands work against the local stack
- [x] 6.2 Run `npx nx affected -t lint test build` and verify it passes for `api`, `api-contract`, `api-client` and `web`
- [x] 6.3 With the local stack and the API (`local` profile): register, verify via Mailpit, log in with curl (cookie jar), call `/api/auth/me`, refresh, replay the old cookie and log out; verify each answer matches the spec

## Workflow follow-up

- Run `/sentry-skills:code-simplifier` and then `/sentry-skills:code-review` on the changed files before committing (see `AGENTS.md`).
- Archive the change inside the pull request before it is merged.
