# Design

## Context

The API is stateless, runs as one instance and is not deployed yet (CC-37). Every path is open except `/api/auth/me` and `/api/cards/**`. Errors are RFC 9457 problems produced in `GlobalExceptionHandler`. The web app reaches the API on its own origin (`/api` is proxied). The access token lives in the memory of a tab, the refresh token in a cookie that all tabs of a browser share.

## Goals / Non-Goals

**Goals:** slow down password guessing, mail flooding and address probing; make "forgot to protect it" impossible; never let a tab act for another account than the one it shows.

**Non-Goals:** protection against volumetric denial of service (that belongs in front of the API), limits shared between instances, captchas, account lockout that needs an administrator, telling other tabs about a login or logout.

## Decisions

**Bucket4j core with one Caffeine cache per limit.** A bucket per key, in memory. Buckets refill gradually and are dropped after one idle period: by then they are full again, so nothing is lost. The number of buckets is capped. A plain map would need its own clean-up; the Bucket4j Spring Boot starter and its cache integrations are made for shared stores we do not have.

**Four limits, in `ccards.rate-limits`.**

| Limit             | Key                                                   | Default          |
| ----------------- | ----------------------------------------------------- | ---------------- |
| `auth-per-ip`     | client IP, all public auth calls except the next row  | 30 per 15 min    |
| `session-per-ip`  | client IP, `refresh` and `logout`                     | 120 per minute   |
| `login-per-email` | e-mail address of a login                             | 10 per 15 min    |
| `mail-per-email`  | e-mail address of a reset or verification request     | 5 per hour       |

Refresh runs on every page load, so it cannot share the strict limit. Every attempt counts, not only failed ones: that needs no second step after the password check and so cannot be raced.

**IP limits in an MVC interceptor, e-mail limits in the services.** The interceptor covers `/api/auth/**` minus `/me`, so a new auth endpoint is limited without anyone thinking of it, and its exception reaches `GlobalExceptionHandler` like any other. The e-mail address is only known after the body is read, and limiting attempts per account is a business rule, so the services do that, before the password check and before looking the address up. The answer is therefore the same for registered and unknown addresses.

**A monotonic timer, not the `Clock` bean.** Limits measure elapsed time, so a change of the system time must not affect them. Tests pass their own timer.

**Keys.** IPv6 clients are limited per /64, because one customer owns at least that many addresses. The e-mail key folds letter case the way the database comparison does (upper, then lower), otherwise `ı` or `ſ` would give a fresh limit for the same account. It is hashed, so the size of the input does not matter and no addresses are kept in memory.

**Client IP is the connection's address.** `X-Forwarded-For` is ignored by default because anyone can send it. A deployment behind a proxy sets `SERVER_REQUEST_HEADER_FORWARDED_STRATEGY=web-server`, with which Tomcat accepts the header only from internal proxies.

**Deny by default** in `SecurityConfig`: a list of public paths, `anyRequest().authenticated()`. The public auth operations are listed one by one for `POST`, not as `/api/auth/**`. Error dispatches stay open, otherwise a failure in a filter would turn into a 401. `ContractSecurityTests` calls every operation of the contract without a token and compares with its `security`, so the two cannot drift apart.

**One Content-Security-Policy for the whole API.** Swagger UI needs its own scripts, inline styles and `data:` images; everything else is forbidden. A stricter one for JSON only would need a second filter chain and gain little.

**No CORS configuration, CSRF protection stays off.** Web app and API share an origin, so no other origin needs access; without CORS headers browsers refuse to let one read answers or send JSON. The refresh cookie is the only credential a browser attaches by itself. `SameSite=Strict` keeps it off cross-site requests. A page on a sibling subdomain counts as same-site: it could trigger a refresh or logout but not read the token, which is a nuisance and not a breach.

**`userId` in the token response instead of decoding the JWT in the browser.** The web app stays unaware of the token's format. `AuthStore` keeps it next to the access token. A refresh that returns another `userId` fails like any failed refresh, plus a notification that says why. The interceptor remembers whose call it was and does not repeat it once the session has ended or belongs to someone else; without that, a second call failing just after the switch would start a new refresh and adopt the other account.

**The other tab keeps working.** The refresh that detects the switch has rotated the other account's cookie, and the browser already stored the new one.

## Risks / Trade-offs

- [Someone can use up the login limit of an address and lock its owner out for a while] → a new attempt becomes available every 90 seconds, existing sessions are not affected, and the IP limit makes it cost several addresses to keep up. Accepted; without this limit guessing from many addresses is unlimited. The mail limit can be used up the same way, which delays a reset by at most 12 minutes per mail.
- [People behind one public address share a limit] → 30 per 15 minutes is ample for a household; configurable.
- [A restart forgets the limits, and each instance would count on its own] → accepted while there is one instance.
- [Requests rejected with 401 for a bad bearer token are not counted] → they cost one signature check and reveal nothing.
- [Wrong proxy setting puts everybody in one bucket] → documented for the deployment (CC-37).
- [Logging out in a tab whose cookie was replaced ends the other account's session] → fails on the safe side.
