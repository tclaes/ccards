# Proposal

## Why

A person who forgets their password has no way back into their account today: the only way in is the password itself. Resetting it through a one-time link sent to the verified e-mail address restores access without support work, and revoking every login at the same time takes a stolen session away when the reset is done because of a leak. Issue #21 (CC-21).

## What Changes

- Add `POST /api/auth/forgot-password` with an e-mail: always answers `202`, whether or not the address is registered. Only an `ACTIVE` account gets an e-mail with a one-time reset link; earlier reset links of that account stop working. The mail is sent off the request thread, so the response time does not tell whether a mail went out.
- Add `POST /api/auth/reset-password` with the token and a new password: a valid, unexpired, unused token sets the new password (same rules as registration), uses up every reset token of the user and revokes all of the user's refresh tokens, then answers `204`. An unknown, expired or used token gives one `400` answer; a password that breaks the rules gives `400` naming `password`.
- Reset tokens work like verification tokens (256 random bits, only a SHA-256 hash stored) but expire after 1 hour.
- Add the web pages `/forgot-password` (ask for a link, neutral confirmation) and `/reset-password` (choose a new password from the link), and a "Forgot your password?" link on the login page.
- Extend `libs/api-contract/openapi.yaml` with both operations and their schemas.
- Out of scope: changing the password while logged in, rate limiting and the timing of the existing resend-verification endpoint (CC-22). Access tokens already issued stay valid until they expire (at most 15 minutes); only refresh tokens are revoked.

## Capabilities

### New Capabilities

- `password-reset`: requesting a reset link, the one-time reset token and its mail, setting a new password with it, and revoking the user's logins afterwards.
- `password-reset-page`: the web pages to request a reset link and to choose a new password, and the link to them from the login page.

### Modified Capabilities

None. The login page only gains a link, which `password-reset-page` owns.

## Impact

- `apps/api`: migration `V10__create_password_reset_token.sql` (V9 is taken by CC-19, PR #80), token entity and repository, `PasswordResetService`, `PasswordResetMailer` with a Thymeleaf template, async event handling (`@EnableAsync`), a delete-by-user query on `RefreshTokenRepository`, a password setter on `User`, two operations in `AuthController`, one new exception mapping in `GlobalExceptionHandler`.
- `libs/api-contract`: two operations and two request schemas; the generated Java interfaces and the TypeScript client pick them up.
- `apps/web`: two routes and a `features/account/reset-password` folder; the client-side password rules move from `features/account/register` to `shared/utils/form` because two forms use them now.
- No card code changes, so it does not overlap with CC-19.
