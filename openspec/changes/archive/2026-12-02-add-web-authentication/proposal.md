# Proposal

## Why

The API can register users, verify e-mail addresses and log them in with a JWT access token and a refresh-token cookie (#16, #17, #18), but the web app has no way to use any of it: a person cannot sign up, log in or stay logged in. This change makes the app usable end to end and is the base for per-user cards (#19) and the later account features.

## What Changes

- Add `/login` and `/register` pages. Registration ends with a "check your inbox" message that links to the existing `/verify-email` page flow.
- Add an `AuthStore` (signals) that holds the access token in memory, with `login`, `refresh`, `logout` and session restore.
- Restore the session on app start by exchanging the refresh-token cookie, so a reload does not log the person out.
- Add a functional HTTP interceptor that sends the access token on API calls and, on a 401, refreshes once and retries the call; a failed refresh ends the session and sends the person to `/login`.
- Add route guards: the card routes need a logged-in user, `/login` and `/register` are for guests only; `/verify-email` stays public.
- Add a log-out control to the cards overview header.
- Let the shared input field render a password input.
- No API or contract change.

## Capabilities

### New Capabilities
- `web-authentication`: login, registration and session handling in the web app: the pages, the in-memory session, token attachment and refresh, route guards and logging out.

### Modified Capabilities

None.

## Impact

- `apps/web`: new `core/auth` (store, interceptor, guards), new `features/account/login` and `features/account/register`, `app.routes.ts`, `app.config.ts`, `cards-page` header, `ui/input-field` (password type).
- `docs/ARCHITECTURE.md` and the README: describe the auth flow in the web app.
- Out of scope: password reset (#21), per-user card filtering (#19), "remember me" choices, e-mail change, E2E tests (#35).
- The backend does not yet require a token for `/api/cards`; the interceptor sends one anyway so nothing changes in the web app when #19 lands.
