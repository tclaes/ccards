# Design

## Context

The API issues a 15-minute access token in the response body and a single-use refresh token as an `HttpOnly`, `SameSite=Strict`, `Path=/api/auth` cookie. A refresh token that is presented twice ends the whole login session. The web app is same-origin with the API (`nx serve web` proxies `/api`), so the browser sends the cookie on `/api/auth/*` calls without extra setup. The generated `AuthService` in `@ccards/api-client` already has `login`, `registerUser`, `refreshToken`, `logout` and `getCurrentUser`. Today `/api/cards` does not require a token; only `/api/auth/me` does. Existing pieces to reuse: `errorInterceptor` with `SKIP_ERROR_NOTIFICATION`, the Signal Forms based `InputField`, and the `/verify-email` page.

## Goals / Non-Goals

**Goals:**
- A person can register, verify, log in, reload and log out without ever seeing a token.
- Expired access tokens are renewed without the calling code knowing.
- Follow the smart / dumb rule in `docs/ARCHITECTURE.md`.

**Non-Goals:**
- Password reset, per-user card filtering, roles in the UI.
- Cross-tab session sync.
- Sending a token on requests that the API does not authenticate.

## Decisions

**Access token in memory only.** `AuthStore` keeps the `accessToken` in a signal; being logged in means having one (no `/api/auth/me` call, because nothing shows the user yet). Nothing goes to web storage. An XSS cannot read the long-lived refresh token (it is `HttpOnly`) and the access token is gone on reload. Alternative: `localStorage` — simpler, but any script on the page could steal a token.

**Restore on start with `provideAppInitializer`.** Before the first navigation, `AuthStore.restore()` calls `refreshToken` (cookie). A 401 means "logged out"; any other failure also starts logged out. Awaiting it means guards see the final state, with no flash of the login page. Alternative: let the guard restore lazily — spreads the logic over guards and the interceptor.

**One functional `authInterceptor`, ordered after `errorInterceptor`.** It adds the bearer header to relative `/api/` calls except those under `/api/auth/`, which are about the session itself and use the cookie. On a 401 for a call that had a token it calls `AuthStore.refresh()` and repeats the request once. `refresh()` stores one in-flight observable (shared with `shareReplay`) so parallel 401s cause one refresh; a rotated refresh token would otherwise be presented twice and end the session. The refresh call and the retried call skip the retry logic through an `HttpContextToken`. When the refresh fails the store clears the session and the interceptor navigates to `/login?returnUrl=…`, then rethrows. Being closer to the network than `errorInterceptor` means the error toast never sees a 401 that the retry healed; the refresh, login and logout calls set `SKIP_ERROR_NOTIFICATION` themselves. When the refresh fails the caller still gets the original 401, so the usual error notification for that call appears.

**Guards as plain functions.** `authGuard` returns `true` or a `UrlTree` for `/login` with `returnUrl`; `guestGuard` returns a `UrlTree` for `/cards` when logged in. The card routes become children of one guarded parent route, so a new card route is protected by default.

**Smart pages, dumb forms.** `LoginPage` and `RegisterPage` (smart, in `features/account/…`) call `AuthStore` and the router. `LoginForm` (dumb) takes `submitting` and emits the credentials, like `ResendVerificationForm`; `RegisterForm` (dumb) takes a `register` function that returns the server's problems, like `CardForm`, so they can show at the fields. `FormProblem` moves to `shared/utils/form` because a second feature now uses it. Form rules use Signal Forms; the password rule (12+ characters, a letter and a digit) mirrors the API and lives next to the register form, since the API stays the authority.

**Password input in `InputField`.** Extend `type` to `'text' | 'email' | 'password'`; the `autocomplete` input already exists (`current-password`, `new-password`). Alternative: a separate `PasswordField` — duplicated markup for one attribute.

**401 on login is handled inline.** The login call sets `SKIP_ERROR_NOTIFICATION`; a 401 shows one neutral message that also offers the resend link, since the API answers the same for a wrong password and an unverified account. The 401 message links to `/verify-email`, whose form sends a new link. Registration does the same for 409.

**Log-out control in the cards header.** The overview already has the brand header; a button there calls `AuthStore.logout()`, which ends the local session even if the API call fails, so a flaky network cannot trap a person in a session.

## Risks / Trade-offs

- [The refresh cookie is `Secure` unless configured otherwise] → Local dev already uses the configured non-secure setting; document in the README that the web app needs it on plain HTTP.
- [Two tabs refreshing at once present the same rotated token and end the session] → Accepted for now; the person logs in again. Cross-tab locking is a non-goal.
- [Start-up waits for one refresh call] → Only when a cookie exists in practice (a logged-out visitor gets a fast 401); acceptable.
- [Cards are not yet protected by the API] → The guards are UX only. Real protection arrives with #19.
