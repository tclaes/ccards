# Tasks

## 1. Contract

- [x] 1.1 Add `POST /api/auth/verify-email` (`verifyEmail`, 204/400/500, one 400 response with the `Problem` schema covering both a missing and an unusable token), `POST /api/auth/resend-verification` (`resendVerification`, 202/400/500), and the schemas `VerifyEmailRequest` (`token`) and `ResendVerificationRequest` (`email`) to `libs/api-contract/openapi.yaml`; describe in `registerUser` that a verification e-mail is sent; verify `npx nx run api-contract:validate` passes and the generated `AuthApi` and web `AuthService` expose both operations

## 2. Token storage

- [x] 2.1 Add Flyway `V7__create_email_verification_token.sql` (`id`, `user_id` with `on delete cascade`, unique `token_hash varchar(64)`, `expires_at`, `created_at`) and the `EmailVerificationToken` entity and repository (find by hash, delete by user); verify repository tests on PostgreSQL cover a round trip, the unique hash, delete by user and cascade on user delete, and `FlywayMigrationTests` still passes
- [x] 2.2 Add a `Clock` bean and a token generator (32 `SecureRandom` bytes, Base64url without padding) with SHA-256 hex hashing; verify unit tests show the token is 43 URL-safe characters, two tokens differ and the hash is 64 hex characters that differs from the token

## 3. Verification service and mail

- [x] 3.1 Add `EmailVerificationService` with `issueToken(user)` (delete the user's tokens, save the hashed token with `expires_at = now + 24h`, publish `VerificationTokenIssued`), `verify(token)` (missing or expired row → `InvalidVerificationTokenException`; otherwise user `ACTIVE`, all tokens of the user deleted) and `resend(email)` (normalised; only a `PENDING_VERIFICATION` user gets `issueToken`); verify service tests with a fixed `Clock` cover valid, 23h59m, just over 24h, second use, unknown token, a replaced token after resend, resend for unknown / active / pending users and an upper-case address
- [x] 3.2 Call `issueToken` from `UserService.register` inside its transaction; verify the existing `UserServiceTests` still pass and a new test shows a rejected registration (400 or 409) publishes no event
- [x] 3.3 Add `spring-boot-starter-thymeleaf`, the `ccards.web-base-url` and `ccards.mail.from` settings (read with `@Value`), the template `templates/mail/verify-email.html`, and `VerificationMailer` in a new `mail` package (`@TransactionalEventListener(AFTER_COMMIT)`, HTML mail through `JavaMailSender`, failures logged without the token); verify a test with a mocked `JavaMailSender` checks recipient, sender, subject and the link `<web-base-url>/verify-email?token=<token>` in the body, that a send failure is logged and does not throw, and that the default profile still starts without a mail host

## 4. API

- [x] 4.1 Implement `verifyEmail` (204) and `resendVerification` (202) in `AuthController` and map `InvalidVerificationTokenException` to a 400 problem in `GlobalExceptionHandler`; verify controller tests cover 204, 400 problem for an invalid token, 400 with `errors` naming `token` for an empty body, 202 for any well-formed address, 400 naming `email` for `not-an-email`, and unauthenticated access
- [x] 4.2 Add an end-to-end test against the Testcontainers database with a mocked `JavaMailSender`: register, take the token from the sent mail, verify it, check the user is `ACTIVE` and enabled in the `UserDetailsService`, and check a second verify of the same token gives 400
- [x] 4.3 Document verification (flow, token rules, endpoints, settings, how to read the mail in Mailpit) in the README section "Users and registration" and the `mail` package in `docs/ARCHITECTURE.md`; verify the documented curl commands work against the local stack

## 5. Web page

- [x] 5.1 Add the `verify-email` route and `features/account/verify-email/` with `verify-email.model.ts` (view states), the smart `VerifyEmailPage` (reads `token`, calls `verifyEmail` once with `SKIP_ERROR_NOTIFICATION`, no call without a token) and its CSS; verify component tests cover loading, verified with a link to `/cards`, invalid on 400 without a toast, invalid without a token and no API call, and failed with a retry on 500
- [x] 5.2 Add the dumb `ResendVerificationForm` (required, well-formed e-mail, emits the address) and wire it in the page to `resendVerification` with the neutral confirmation; verify tests cover the validation messages with no request sent, a submit that emits the address and the confirmation after 202
- [x] 5.3 Run `/modern-web-guidance` for the page markup and form, and verify `npx nx lint web` (including stylelint) passes

## 6. Integration check

- [x] 6.1 Run `npx nx affected -t lint test build` and verify it passes for `api`, `api-contract`, `api-client` and `web`
- [x] 6.2 With the local stack, API (`local` profile) and web app running: register with curl, open the link from Mailpit in the browser and verify the page reports the account as active; open the same link again and verify the invalid-link message; request a new link from the page and verify a new mail arrives in Mailpit

## Workflow follow-up

- Run `/sentry-skills:code-simplifier` and then `/sentry-skills:code-review` on the changed files before committing (see `AGENTS.md`).
- Archive the change inside the pull request before it is merged.
