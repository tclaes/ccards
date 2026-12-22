# Tasks

## 1. Contract

- [x] 1.1 Add top-level `security: bearerAuth`, `security: []` on the public operations, a `TooManyRequests` response (with `Retry-After`) on the public auth operations and `userId` in `AccessTokenResponse`; verify `npx nx validate api-contract` passes and the generated clients still build

## 2. Rate limiting

- [x] 2.1 Add Bucket4j and Caffeine, and the package `ratelimit` with `RateLimit`, `RateLimitProperties`, `RateLimiter` and `RateLimitExceededException`; verify unit tests with a settable `Clock` cover the limit, separate keys, gradual refill, the retry time and an invalid configuration
- [x] 2.2 Limit `/api/auth/**` per client address with an interceptor and map the exception to a 429 problem with `Retry-After`; verify tests cover every public auth operation, the separate limit for refresh and logout, `/me` not being limited, another address, IPv6 /64 and a forged `X-Forwarded-For`
- [x] 2.3 Limit logins and requested mails per e-mail address in the services; verify tests cover the limit before the password check, letter case, unknown addresses and both mail operations sharing a limit

## 3. Deny by default and headers

- [x] 3.1 Turn `SecurityConfig` into a list of public paths with `anyRequest().authenticated()`; verify `ContractSecurityTests` compares every contract operation, and the error and health tests cover 401 without and 404 with a token
- [x] 3.2 Add the Content-Security-Policy and Referrer-Policy; verify a test covers the headers and the absence of CORS headers, and that Swagger UI renders in a real browser without policy violations

## 4. Loose ends from earlier changes

- [x] 4.1 Send the verification mail asynchronously; verify the mail tests wait for it and a test shows the answer does not wait for a slow mail server
- [x] 4.2 Return `userId` from login and refresh; verify controller and API tests
- [x] 4.3 Let `AuthStore` and `authInterceptor` end the session when a renewal returns another account; verify tests cover the switch, a second call failing after it, and the same account

## 5. Documentation and check

- [x] 5.1 Document limits, proxy setting, public paths, headers, CORS and CSRF strategy in the README, and the `ratelimit` package in `docs/ARCHITECTURE.md`
- [x] 5.2 Run `npx nx run-many -t lint test build` with Docker and verify it passes for every project
