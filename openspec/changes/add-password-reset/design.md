# Design

## Context

E-mail verification (CC-17) already has everything a reset needs in another shape: `SecureTokens` (256-bit token, SHA-256 hash), a token table per purpose, a service that publishes an event, and a mailer that sends a Thymeleaf mail after commit. Login (CC-18) keeps refresh tokens in `refresh_token`, grouped in families per login. Passwords are BCrypt hashes in `users.password_hash`, validated by `@ValidPassword`. The web app has the same pattern for verification: a page that reads `token` from the query string and a small dumb form.

CC-19 (PR #80) is changing the card code, `SecurityConfig` and adds migration V9 at the same time. This change stays out of card code and needs no `SecurityConfig` change, because every path under `/api/auth` except `/api/auth/me` is already open.

## Goals / Non-Goals

**Goals:**
- Reset a forgotten password through a one-time link, without telling anyone whether an address is registered.
- End every login of the user after a reset.

**Non-Goals:**
- Changing the password while logged in.
- Rate limiting, and the timing leak of `resend-verification` (CC-22).
- Revoking access tokens that were already issued; they are stateless and live 15 minutes.

## Decisions

**Own table and entity, not a `purpose` column on the verification table.** `password_reset_token` (V10) has the same columns as `email_verification_token`. A shared table would need a discriminator in every query and couple two lifetimes and two rules; two small tables stay obvious. The entity and repository mirror `EmailVerificationToken`. V10 rather than V9 because PR #80 claims V9; if this change merges first, renumber nothing, because Flyway applies V9 before V10 on a fresh database and CI always starts fresh (a long-lived database would need `outOfOrder`, which no environment has yet).

**One hour lifetime.** A reset link grants access to the account, so it lives much shorter than a verification link (24 hours). One hour is the common choice and enough to switch to the mail app.

**Only `ACTIVE` accounts get a mail.** A pending account has never proven its address; it should verify first, and the verify page already offers a new link. Unknown and pending addresses get the same `202` as active ones.

**Validate first, then look up the token.** `reset` validates token and password with Bean Validation before touching the database, so a weak password does not use up the token and the person can try again from the same link.

**Revoke by user.** A reset deletes every `refresh_token` row of the user with one bulk `delete ... where user = :user` (new `RefreshTokenRepository.deleteByUser`), in the same transaction that stores the new password. The next refresh from any device finds no row and gets 401, as for any unknown token.

**Send the mail asynchronously.** `PasswordResetMailer` listens with `@TransactionalEventListener` and `@Async`, enabled by `@EnableAsync` on `ApiApplication`, using Boot's auto-configured `applicationTaskExecutor`. Without it the request would wait for SMTP only for active accounts, and the answer time would reveal which addresses are registered, which is what the issue forbids. The verification mailer keeps its synchronous send; changing it is CC-22's call.

**A separate mailer, not a generic one.** `PasswordResetMailer` has the same shape as `VerificationMailer` but its own template, subject, path and event. Two similar classes are cheaper than a generic mailer abstraction (YAGNI: extract at the third).

**`User.setPasswordHash`.** The service encodes with the `PasswordEncoder` and sets the hash; the entity stays a plain data holder like `setStatus`.

**Web: one folder `features/account/reset-password`.** It holds `ForgotPasswordPage` with a dumb `ForgotPasswordForm` (e-mail) and `ResetPasswordPage` with a dumb `NewPasswordForm` (password). The reset form takes a `reset` function returning `FormProblem[]`, like `RegisterForm`, so a `password` problem from the API shows at the field; a 400 without field errors means the token was rejected and the page switches to the invalid-link view. `password-rules.ts` moves to `shared/utils/form` because register and reset both use it. `/forgot-password` uses `guestGuard`; `/reset-password` is open like `/verify-email`.

## Risks / Trade-offs

- [An `@Async` failure is invisible to the caller] → the mailer logs it, like the verification mailer; the person can request another link.
- [Access tokens survive the reset for up to 15 minutes] → accepted; documented. Short lifetime is the existing mitigation.
- [V10 before V9 is merged] → on a fresh database Flyway runs them in order; there is no long-lived database yet.
- [Same 202 but a different number of rows written] → not observable from outside; timing of the database work is far below network noise.
