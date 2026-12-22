# Proposal

## Why

Anyone can guess passwords, flood a mailbox with reset links or probe for registered addresses as fast as the API answers, and a new endpoint is public unless someone remembers to protect it. Two gaps found in earlier reviews also remain: a browser tab silently switches to another account when a second tab logs in as someone else, and the answer time of `resend-verification` hints at which addresses are waiting for verification. Issue #22 (CC-22).

## What Changes

- Limit how often the public `/api/auth` endpoints can be called per client IP address, and additionally how often one e-mail address can be used to log in and to request mails (`resend-verification`, `forgot-password`). Over the limit the answer is a `429` problem with `Retry-After`. Limits are configurable.
- **BREAKING** Deny by default: every path needs an access token except an explicit list (the public auth operations, Swagger UI, the contract, `/api/health`). An unknown path therefore answers `401` without a token and `404` with one; it was always `404`.
- The contract requires `bearerAuth` at the top level; public operations opt out with `security: []`. A test keeps contract and API in agreement.
- Send a Content-Security-Policy and Referrer-Policy next to Spring Security's default headers. Document the CORS (none, same origin) and CSRF (refresh cookie) strategy.
- Send the verification mail off the request thread, like the reset mail.
- Login and refresh also return the `userId`. The web app uses it to notice that a renewed token belongs to another account; it then ends the session in that tab instead of continuing as the other person.
- Out of scope: hiding that an address is registered when registering (the `409` stays; the IP limit slows down probing), limits shared between several API instances, headers for the web app's own pages (they are set by whatever hosts it, CC-37), and cleaning up expired tokens.

## Capabilities

### New Capabilities

- `rate-limiting`: which requests are limited, by what, and how the API answers over the limit.
- `api-security-hardening`: deny by default, its agreement with the contract, security headers and the cross-origin rules.

### Modified Capabilities

- `user-authentication`: login and refresh return the user's id; the public endpoints become the only open ones.
- `web-authentication`: a renewal that returns another account ends the session in that tab.
- `api-error-handling`: an unknown path answers 404 only to an authenticated client.
- `api-service`: the same for management paths that are not exposed.
- `email-verification`: the answer time of a resend does not reveal accounts either.

## Impact

- `apps/api`: new package `ratelimit`, `SecurityConfig`, `VerificationMailer`, the three auth services, `IssuedTokens`, `GlobalExceptionHandler`, `application.yml`. New dependencies: Bucket4j (named in the issue) and Caffeine (version managed by Spring Boot).
- `libs/api-contract`: top-level security, a `429` response on the public auth operations, `userId` in `AccessTokenResponse`.
- `apps/web`: `core/auth` only.
- Behind a reverse proxy the API must be told to trust it (`server.request.header.forwarded.strategy`), otherwise all visitors share one IP limit. Documented in the README.
