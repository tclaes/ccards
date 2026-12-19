# Tasks

## 1. Contract

- [x] 1.1 Add `POST /api/auth/forgot-password` (`forgotPassword`, 202/400/500), `POST /api/auth/reset-password` (`resetPassword`, 204/400/500, one 400 response covering field errors and an unusable token) and the schemas `ForgotPasswordRequest` (`email`) and `ResetPasswordRequest` (`token`, `password`) to `libs/api-contract/openapi.yaml`; verify `npx nx run api-contract:validate` passes and the generated `AuthApi` and web `AuthService` expose both operations

## 2. Token storage

- [x] 2.1 Add Flyway `V10__create_password_reset_token.sql` (same columns as `email_verification_token`) and the `PasswordResetToken` entity and repository (find by hash, delete by user); add `RefreshTokenRepository.deleteByUser` and `User.setPasswordHash`; verify repository tests on PostgreSQL cover a round trip, delete by user and the refresh-token delete leaving other users' tokens, and `FlywayMigrationTests` still passes

## 3. Reset service and mail

- [x] 3.1 Add `PasswordResetService` with `request(email)` (normalised and validated; only an `ACTIVE` user gets its tokens replaced by a new one with `expires_at = now + 1h` and a `PasswordResetTokenIssued` event) and `reset(token, password)` (validate both first; missing or expired row → `InvalidResetTokenException`; otherwise encode and set the password, delete the user's reset and refresh tokens); verify unit tests with a fixed `Clock` cover active / pending / unknown / upper-case addresses, 59 minutes, just over 1 hour, second use, a replaced token, a weak password that leaves the token usable, and revoked refresh tokens
- [x] 3.2 Add `@EnableAsync`, the template `templates/mail/reset-password.html` and `PasswordResetMailer` (`@Async @TransactionalEventListener`, link `<web-base-url>/reset-password?token=<token>`, failures logged without the token); verify a test with a mocked `JavaMailSender` checks recipient, sender, subject and link, and that a send failure is logged and does not throw

## 4. API

- [x] 4.1 Implement `forgotPassword` (202) and `resetPassword` (204) in `AuthController` and map `InvalidResetTokenException` to a 400 problem in `GlobalExceptionHandler`; verify controller tests cover 202, 400 naming `email`, 204, 400 problem for an invalid token, 400 naming `password` and `token`
- [x] 4.2 Add an end-to-end test against the Testcontainers database: register and verify, log in, request a reset, take the token from the sent mail, reset, check the old refresh cookie gets 401, the old password fails and the new one logs in, and a second reset with the same token gives 400
- [x] 4.3 Document the reset (flow, token rules, endpoints, the async mail) in the README section "Users and registration" and the `mail` package in `docs/ARCHITECTURE.md`

## 5. Web pages

- [ ] 5.1 Move `password-rules.ts` to `shared/utils/form` and update `RegisterForm`; verify the register tests still pass
- [ ] 5.2 Add the `forgot-password` route (`guestGuard`) with `ForgotPasswordPage` and the dumb `ForgotPasswordForm`, and the "Forgot your password?" link on the login page; verify tests cover validation without a request, the request body and the neutral confirmation after 202, and the link on the login page
- [ ] 5.3 Add the `reset-password` route with `ResetPasswordPage` and the dumb `NewPasswordForm`; verify tests cover the password rule without a request, the request body, the success view linking to `/login`, the invalid-link view on a 400 without field errors and without a token (no toast, no form), and a `password` problem from the API shown at the field
- [ ] 5.4 Document the pages in the README section "Login in the web app"; verify `npx nx lint web` (including stylelint) passes

## 6. Integration check

- [ ] 6.1 Run `npx nx affected -t lint test build` and verify it passes for `api`, `api-contract`, `api-client` and `web`

## Workflow follow-up

- Run `/sentry-skills:code-simplifier` and then `/sentry-skills:code-review` on the changed files before merging (not available in cloud sessions; run them locally).
- Archive the change inside the pull request before it is merged.
