# Design

## Context

- `UserService.register` stores a `User` with status `PENDING_VERIFICATION` in one transaction. `UserAccountDetailsService` already enables only `ACTIVE` users, so activation is the only missing piece.
- `spring-boot-starter-mail` is already a dependency and the `local` profile points `spring.mail` at Mailpit. The default profile has no datasource and no mail host; all user beans are `@ConditionalOnProperty("spring.datasource.url")`.
- The contract-first flow, `GlobalExceptionHandler` problem details and the controller → service → repository rule apply as for registration (`docs/ARCHITECTURE.md`).
- The web app has no auth screens yet; features live in `features/<name>` with a smart routed page and dumb parts, and the error interceptor shows a toast unless a call opts out with `SKIP_ERROR_NOTIFICATION`.

## Goals / Non-Goals

**Goals:**
- One-time, expiring tokens that are worthless if the database leaks.
- Never mail a token for a registration that was rolled back.
- Keep mail sending replaceable in tests without an SMTP server.

**Non-Goals:**
- A scheduled clean-up of expired tokens, a plain-text mail alternative, localisation of the mail, retrying failed mails.

## Decisions

**Tokens live in their own table, hashed with SHA-256.** `V7__create_email_verification_token.sql` adds `email_verification_token (id uuid pk, user_id uuid not null references users on delete cascade, token_hash varchar(64) not null unique, expires_at timestamptz not null, created_at timestamptz not null)`. The raw token is 32 bytes from `SecureRandom`, Base64url without padding (43 characters); only its SHA-256 hex is stored and looked up.
- *Why not BCrypt like passwords:* the token must be found by its hash, and BCrypt's salt prevents that. A 256-bit random value cannot be brute-forced, so a fast unsalted hash is enough; the slowness of BCrypt only protects low-entropy secrets like passwords.
- *Why not a column on `users`:* a separate row keeps `users` free of short-lived data and lets resend replace tokens by deleting rows. *Why not a signed stateless token (JWT):* it cannot be used once or revoked without storing state anyway.

**Confirming and resending replace all of a user's tokens.** Verify looks up the hash, rejects a missing or expired row, sets the user `ACTIVE` and deletes every token of that user. Resend deletes the user's tokens and issues a new one. So "used", "replaced" and "unknown" are the same case: no row. Expiry compares `expires_at` with an injected `Clock` bean, which tests replace; the 24-hour lifetime is a constant, not a setting (YAGNI).

**The mail is sent after commit through an application event.** `EmailVerificationService.issueToken(user)` saves the token and publishes `VerificationTokenIssued(email, token)`. `VerificationMailer` handles it with `@TransactionalEventListener(phase = AFTER_COMMIT)`, renders `templates/mail/verify-email.html` with Thymeleaf and sends an HTML mail with `JavaMailSender`. If sending fails, the mailer logs the failure (without the token) and the user asks for a new link; the registration still succeeds.
- *Alternative: send inside the transaction.* A commit failure after sending would mail a token that does not exist, and an SMTP failure would roll back the registration. *Alternative: transactional outbox.* Reliable delivery is not worth a polling job for a dev-stage app.
- `register` calls `issueToken` inside its transaction, so `UserService` depends on `EmailVerificationService`; the mailer lives in a new `mail` package and depends only on the event. Tests replace `JavaMailSender` with a mock and assert on the sent message, so no SMTP server is needed; one manual check in Mailpit covers the real path.

**Settings:** `ccards.web-base-url` (link target, `http://localhost:4200` by default) and `ccards.mail.from` (`no-reply@ccards.local`). The mailer reads both with `@Value`; two values do not need a properties class.

**Thymeleaf through `spring-boot-starter-thymeleaf`.** It brings the `TemplateEngine` the mailer needs, which is the issue's learning goal. Its MVC view resolver stays unused because every controller is a `@RestController`.

**API shape.** `POST /api/auth/verify-email` with `{ token }` → 204, or 400. An operation has one 400 response, so it is described with the `Problem` schema: a missing token gives the usual `ValidationProblem` (which extends `Problem`) through Bean Validation, any unusable token a plain `Problem`. `POST /api/auth/resend-verification` with `{ email }` → 202, validated with the same e-mail rules as registration and normalised the same way. A new `InvalidVerificationTokenException` is mapped in `GlobalExceptionHandler`.

**Web page.** Route `verify-email` → `features/account/verify-email/verify-email-page.ts` (smart). It reads the `token` query parameter, calls the generated `AuthService.verifyEmail` once with `SKIP_ERROR_NOTIFICATION`, and maps the result to a view state (`verifying | verified | invalid | failed`, named in `verify-email.model.ts`). The resend form is a dumb component in the same folder (`resend-verification-form.ts`) that emits the submitted address; the page calls `resendVerification` and shows the neutral confirmation. Existing `@ui` parts (`LoadingIndicator`, `StateMessage`, `InputField`, `Button`) are reused.

## Risks / Trade-offs

- [A lost or failed mail leaves the user pending] → The resend endpoint and the page's form recover from it; the failure is logged.
- [The token travels in a URL and can end up in browser history or logs] → It is single-use, expires in 24 hours and the page exchanges it immediately with a POST.
- [Resend is slower for pending addresses, which hints that an account exists] → Accepted until CC-22 adds rate limiting and enumeration hardening (see proposal).
- [Expired tokens are never cleaned up unless the user verifies or resends] → Rows are tiny and cascade with the user; a clean-up job can come with CC-22 or CC-37 if needed.
- [Two simultaneous confirmations of one token] → Both may answer 204; the end state (user `ACTIVE`, no tokens) is the same, so no lock is needed.

## Migration Plan

`V7` only adds a table. Users registered before this change stay `PENDING_VERIFICATION` and can use the resend endpoint to get a link. Rollback: revert the code; the extra table is harmless.
