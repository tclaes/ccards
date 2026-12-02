# Proposal

## Why

Since CC-16 a new user is stored as `PENDING_VERIFICATION` and nothing ever makes them `ACTIVE`, so no account can be enabled for the login that CC-18 adds. Proving that the person owns the e-mail address closes that gap and is the first defence against accounts registered with someone else's address. Issue #17 (CC-17).

## What Changes

- Registration sends a verification e-mail with a one-time link. The token in the link is random, valid for 24 hours and stored only as a hash. Locally the mail lands in Mailpit.
- Add `POST /api/auth/verify-email` with the token: a valid, unexpired, unused token makes the user `ACTIVE` and is used up. An unknown, expired or used token gives `400`.
- Add `POST /api/auth/resend-verification` with an e-mail: always answers `202`, whether or not the address is registered, and sends a fresh link only when the account still waits for verification. Earlier links of that user stop working.
- The mail is rendered from a Thymeleaf template (`spring-boot-starter-thymeleaf`) and sent with Spring Mail after the registration is committed, so a mail is never sent for a user that was rolled back.
- Add a `/verify-email` page to the web app: it confirms the token from the link and shows that the account is active, or explains that the link is invalid or expired and offers to send a new one.
- Extend `libs/api-contract/openapi.yaml` with both operations and their schemas.
- Out of scope: login and tokens (CC-18), registration and login screens (CC-20), password reset (CC-21), rate limiting and enumeration hardening (CC-22). Registering an address that is already taken still gives `409`, as today.

## Capabilities

### New Capabilities

- `email-verification`: issuing, mailing, confirming and re-sending one-time verification tokens, and the account activation that follows.
- `email-verification-page`: the web page the verification link opens, including the request for a new link.

### Modified Capabilities

- `user-registration-api`: a successful registration now also sends a verification e-mail.

## Impact

- `apps/api`: new migration `V7__create_email_verification_token.sql`, token entity and repository, a verification service, a mail sender with a Thymeleaf template, two new operations in `AuthController`, new exceptions in `GlobalExceptionHandler`. New dependency `spring-boot-starter-thymeleaf`. New settings for the link base URL, sender address and token lifetime.
- `libs/api-contract`: two operations, request schemas; the generated Java interfaces and TypeScript client pick them up.
- `apps/web`: new route and feature folder for the verification page.
- Default profile: unchanged. Like registration, verification only exists when a datasource is configured, so `npx nx test api` still needs no database or mail server.
- Known trade-off: sending the resend mail in the request makes the `202` slightly slower for registered addresses than for unknown ones. Accepted for now; CC-22 handles enumeration and rate limits.
