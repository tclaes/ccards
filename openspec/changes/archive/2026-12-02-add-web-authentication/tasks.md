# Tasks

## 1. Auth store and session

- [x] 1.1 Add `AuthStore` in `core/auth` (a signal for the access token; `login`, `refresh` with one shared in-flight call, `logout`, `restore`) with unit tests for login, shared refresh, failed refresh and logout-despite-API-failure; `nx test web` passes
- [x] 1.2 Run `restore()` through `provideAppInitializer` in `app.config.ts`; a test shows a 401 starts logged out without a notification and a valid cookie logs in

## 2. HTTP interceptor

- [x] 2.1 Add `authInterceptor` (bearer header on `/api/` except public auth paths; on 401 refresh once and retry; on refresh failure navigate to `/login?returnUrl=…`) and register it before `errorInterceptor`; interceptor tests cover the header, public paths, retry, three parallel 401s with one refresh, refresh failure and no second retry

## 3. Guards and routes

- [x] 3.1 Add `authGuard` and `guestGuard`; group the card routes under one guarded parent route, add `/login` and `/register` behind `guestGuard`, keep `/verify-email` public; guard tests cover the redirect with `returnUrl`, the guest redirect and the public route

## 4. UI

- [x] 4.1 Add the `password` type to `ui/input-field` and verify with a unit test that the input is masked and passes its `autocomplete`
- [x] 4.2 Add `LoginForm` (dumb) and `LoginPage` (smart) at `/login`: required fields, inline 401 message with the resend link, redirect to `returnUrl` or `/cards`; component tests cover each scenario in the spec
- [x] 4.3 Add `RegisterForm` (dumb) and `RegisterPage` (smart) at `/register`: client-side password rules, "check your inbox" after 201, inline 409, server field errors at their fields; component tests cover each scenario in the spec
- [x] 4.4 Add the log-out control to the `cards-page` header; a test shows it logs out and navigates to `/login`

## 5. Documentation and checks

- [x] 5.1 Describe the web auth flow (in-memory access token, restore on start, interceptor, guards) in `docs/ARCHITECTURE.md` and the README; check that the described commands and paths exist
- [x] 5.2 Run `npx nx affected -t lint test build` and start the stack with `nx serve`: register, verify through Mailpit, log in, reload, open `/cards`, log out; all pass and each step works in the browser

## Workflow follow-up

- Run `/sentry-skills:code-simplifier`, then `/sentry-skills:code-review`, on the changed code before the pull request.
- Archive the change (`/opsx:archive`) inside the pull request before it is merged.
