# ccards

Nx monorepo with an Angular web app (`apps/web`) and a Spring Boot API (`apps/api`).

## Requirements

- Node.js 24 (see `.nvmrc`; run `nvm use`)
- npm
- JDK 21 (for `apps/api`). Maven is **not** needed: the Maven Wrapper (`apps/api/mvnw`) downloads it on first use.

## Stack

| Tool                | Version  |
| ------------------- | -------- |
| Nx                  | 24.0.0   |
| Angular             | 22.2     |
| Vitest (unit tests) | 4.x      |
| TypeScript          | 6.0      |
| ESLint, Prettier    | 9.x, 3.x |
| Spring Boot         | 4.2      |
| Java                | 21       |
| Maven (via wrapper) | 3.10     |

The web app uses standalone components, signals and zoneless change detection (no `zone.js`).

### Why Maven and Spring Boot 4.2

- **Maven** over Gradle: it is the most common build tool in Spring Boot docs and projects, and the declarative `pom.xml` is easy to learn from. The wrapper pins the version for everyone.
- **Spring Boot 4.2** instead of the "Spring Boot 3" in issue #2: 4.2 is the current release, and the 3.x line no longer gets free security patches. Watch out when following 3.x tutorials: some starters have new names in 4.x (for example `spring-boot-starter-webmvc`, and the test starters per module).

## Project structure

```text
apps/
  web/                         Angular front end
  api/                         Spring Boot back end
    pom.xml                    Maven build (parent: spring-boot-starter-parent)
    mvnw, mvnw.cmd, .mvn/      Maven Wrapper
    project.json               Nx targets (serve / build / test call ./mvnw)
    src/main/java/com/ccards/api/
      ApiApplication.java      entry point (@SpringBootApplication)
      controller/              HTTP layer: @RestController, no business logic
      service/                 business logic and transactions
      repository/              data access (Spring Data)
    src/main/resources/
      application.yml          configuration (port, Actuator)
    src/test/java/...          tests (JUnit 5, Spring Boot Test)
```

The back end is split into layers. Dependencies only point downwards: **controller → service → repository**, never the other way round. A controller never calls a repository directly.

## Getting started

```sh
nvm use
npm ci
```

## Commands

Web app:

```sh
npx nx serve web   # dev server on http://localhost:4200
npx nx lint web    # ESLint
npx nx test web    # unit tests (Vitest)
npx nx build web   # production build to dist/apps/web
```

API:

```sh
npx nx serve api   # starts the API on http://localhost:8080
npx nx test api    # JUnit tests (./mvnw test)
npx nx build api   # executable JAR in apps/api/target/
java -jar apps/api/target/api-0.0.1-SNAPSHOT.jar   # run the built JAR
```

Health check: `curl http://localhost:8080/api/health` returns `{"status":"UP"}`.

The first API command is slow, because the wrapper downloads Maven and the dependencies into `~/.m2`. After that they run from the local cache.

If port 8080 is taken, the API stops with "Port 8080 was already in use". Nx still prints "Successfully ran target serve" in that case (Nx treats a finished continuous target as success), so read the log. To use another port, run `SERVER_PORT=8081 npx nx serve api`.

Formatting:

```sh
npm run format:check   # Prettier check
npm run format         # Prettier write
```

## Local stack (PostgreSQL + Mailpit)

Needs Docker with Compose v2. The stack lives in `apps/api/compose.yaml`:

```sh
cd apps/api
docker compose up -d       # start PostgreSQL and Mailpit
docker compose down        # stop (data is kept in the `ccards_postgres-data` volume)
docker compose down -v     # stop and wipe the database
```

| Service    | Host address          | Notes                                        |
| ---------- | --------------------- | -------------------------------------------- |
| PostgreSQL | `localhost:5432`      | database/user/password: `ccards` (dev only)  |
| Mailpit    | SMTP `localhost:1025` | catches all mail, nothing leaves the machine |
| Mailpit UI | http://localhost:8025 | read the captured mail                       |

Ports are bound to `127.0.0.1` only. To change ports or credentials, copy `apps/api/.env.example` to `apps/api/.env` (git-ignored). Compose and `nx serve` both read it. If a port is taken (for example another PostgreSQL on 5432), compose fails with "port is already allocated"; set `POSTGRES_PORT` in `.env`. Set credential overrides before the first `docker compose up`: PostgreSQL applies `POSTGRES_USER`/`POSTGRES_PASSWORD`/`POSTGRES_DB` only to an empty data directory, so after changing them run `docker compose down -v` to recreate the database (this deletes its data).

Start the API against the stack with the Spring `local` profile:

```sh
npx nx serve api --configuration=local
```

With `local`, `/api/health` also reflects the database: it returns 503 `{"status":"DOWN"}` while PostgreSQL is unreachable. Without the profile (`npx nx serve api`, `npx nx test api`) no database or mail server is needed; the card endpoints are only registered when a datasource is configured, so without the profile `/api/cards` answers 404.

## Database migrations (Flyway)

The database schema is created and changed **only** by [Flyway](https://flywaydb.org/) migrations. Pending migrations run automatically when the API starts with the `local` profile; they are recorded in the `flyway_schema_history` table. Without the profile there is no database, so nothing runs.

- **Location:** `apps/api/src/main/resources/db/migration/`
- **Naming:** `V<number>__<snake_case_description>.sql`, for example `V2__create_loyalty_card.sql` (two underscores). `V1__init.sql` is an empty baseline.
- **Never edit a migration that has been applied** (anywhere, including a teammate's machine). Flyway stores a checksum and refuses to start with "checksum mismatch". Add a new `V<n+1>` that changes the schema instead.
- **Reset locally:** run `docker compose down -v` in `apps/api` to wipe the database (this also removes the containers), then `docker compose up -d --wait` to start PostgreSQL again and wait until it is healthy. The next API start with the `local` profile re-applies every migration from `V1`.
- **Hibernate only validates** (`spring.jpa.hibernate.ddl-auto=validate`). If an entity maps to a table or column no migration created, the API fails at startup with a validation error. We do not use `ddl-auto=update`: it changes the schema silently, leaves no history, cannot be reviewed in a pull request and can behave differently per machine.

The migration tests (`FlywayMigrationTests`) start a throwaway PostgreSQL with Testcontainers. They are skipped, not failed, when Docker is not available, so `npx nx test api` still works without Docker; run it with Docker before merging changes to migrations. Whether Docker is running is an input of the Nx `test` cache, so a result from a run without Docker is never reused once Docker is up.

## Data model: loyalty cards

`V2__create_loyalty_card.sql` creates the `loyalty_card` table; the entity is `LoyaltyCard` in `com.ccards.api.repository`.

- **Fields:** `id` (UUID, generated by the app), `name`, `store`, `cardNumber`, `barcodeType` (`CODE_128`, `EAN_13`, `EAN_8`, `UPC_A`, `QR_CODE`, stored by name and guarded by a CHECK constraint), optional `color` and `note`, `ownerId`, and `createdAt` / `updatedAt` (filled by Spring Data JPA auditing).
- **Usage and favorite:** `usageCount`, `lastUsedAt` (`V4`) and `favorite` (`V5`) are read-only on the entity. Only the atomic updates in `LoyaltyCardRepository` change them, so using or marking a card never changes its `version` or `updatedAt`, and an edit cannot write a stale value back.
- **Ownership is a plain `ownerId` UUID** (the owner's user id), not a relation and not a foreign key, because sharing (CC-29/CC-30) must not depend on a one-to-one owner link. See "Cards per user" below.
- `LoyaltyCardRepositoryTests` (`@DataJpaTest` + Testcontainers) run like the migration tests: skipped without Docker.

## Users and registration

`V6__create_users.sql` creates `users` and `user_role`; the entity is `User` in `com.ccards.api.repository` (the table is not called `user`, a reserved word in PostgreSQL).

- **Fields:** `id` (UUID), `email`, `passwordHash`, `status` (`PENDING_VERIFICATION` or `ACTIVE`), `roles` (`USER`, `ADMIN`, a user may have several) and `createdAt` / `updatedAt`. Status and roles are stored by name behind CHECK constraints.
- **E-mail is unique whatever its letter case:** it is stored trimmed and in lower case, and a unique index on `lower(email)` guarantees it for every writer.
- **`POST /api/auth/register`** (`AuthController` -> `UserService`) takes `email` and `password` and answers `201` with only `id` and `email`. A new user is `PENDING_VERIFICATION` with role `USER` and gets a verification e-mail (see below). An e-mail that is already registered gives `409`. Registration reveals that an address is taken; the rate limits (see "Security hardening") keep anyone from checking many of them.
- **Password rules** (`@ValidPassword`): at least 12 characters, at most 72 **bytes** (BCrypt ignores everything after 72 bytes), with at least one letter and one digit. The password is hashed with BCrypt through the `PasswordEncoder` bean in `SecurityConfig` and never returned or logged.
- **Spring Security checks access tokens.** Every path needs one unless `SecurityConfig` lists it as public: the auth endpoints other than `GET /api/auth/me`, Swagger UI and `/api/health` (see "Security hardening" below). `UserAccountDetailsService` (the `UserDetailsService`, in `com.ccards.api.security`) loads a user by e-mail for the login; only `ACTIVE` users are enabled.
- **Needs a database,** like the card beans: without `spring.datasource.url` there is no `/api/auth/register`, and the default profile excludes Boot's generated in-memory user.
- `UserRepositoryTests` and `AuthApiTests` use Testcontainers and are skipped without Docker.

```sh
curl -i -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' \
  -d '{"email":"tom@example.com","password":"correct horse 42"}'
```

### E-mail verification

A new account becomes `ACTIVE` (and so can log in once CC-18 lands) only after its owner opens the link in the verification e-mail.

- **The mail** is sent by `VerificationMailer` (`com.ccards.api.mail`) with Spring Mail, rendered from the Thymeleaf template `templates/mail/verify-email.html`. It goes out only after the registration has committed (`@TransactionalEventListener`), so a rolled-back registration never gets one, and off the request thread (`@Async`), so the answer time of a resend does not tell whether a mail was sent. A failed send is logged (without the token) and not retried; the user asks for a new link. Locally it lands in Mailpit: http://localhost:8025.
- **The link** points to the web app: `<ccards.web-base-url>/verify-email?token=...` (default `http://localhost:4200`). The sender is `ccards.mail.from` (default `no-reply@ccards.local`). Both are in `application.yml`.
- **Tokens** are 32 random bytes (Base64url, 43 characters) and valid for 24 hours. Only their SHA-256 is stored, in `email_verification_token` (`V7`); a fast hash is enough because a 256-bit random value cannot be guessed, and it keeps the token searchable. A user has at most one usable token: confirming it or asking for a new one removes the others.
- **`POST /api/auth/verify-email`** with `{"token": "..."}` answers `204` and makes the user `ACTIVE`. An unknown, expired, used or replaced token gives the same `400` problem; a missing token gives `400` with `errors` naming `token`.
- **`POST /api/auth/resend-verification`** with `{"email": "..."}` always answers `202`, so it does not tell whether an address is registered. Only an account that is still `PENDING_VERIFICATION` gets a new mail, and its earlier links stop working.
- **The web page** `/verify-email` (`features/account/verify-email`) sends the token from the link to the API and shows the result; for an invalid or expired link it offers a form to request a new one.
- Time comes from the `Clock` bean, so tests fix it instead of waiting 24 hours. API tests replace `JavaMailSender` with a mock and wait for its mails with `MailInbox`.

```sh
# After registering: copy the token from the mail in Mailpit (http://localhost:8025)
curl -i -X POST localhost:8080/api/auth/verify-email -H 'Content-Type: application/json' -d '{"token":"<token>"}'
curl -i -X POST localhost:8080/api/auth/resend-verification -H 'Content-Type: application/json' \
  -d '{"email":"tom@example.com"}'
```

### Login and tokens

`POST /api/auth/login` checks e-mail and password and starts a login session; the web app keeps it going with `POST /api/auth/refresh` (code: `AuthController` -> `AuthenticationService`, security setup in `com.ccards.api.security`).

- **Access token:** a JWT signed with RS256, valid for 15 minutes, returned in the body as `{"accessToken", "tokenType": "Bearer", "expiresIn": 900, "userId"}`. Its `sub` is the user id, `roles` holds the roles (granted as `ROLE_*`), `iss` is `ccards.jwt.issuer`. Send it as `Authorization: Bearer <token>`. Spring Security's OAuth2 resource server checks signature, expiry and issuer on every request; the API keeps no session (no `JSESSIONID`).
- **Refresh token:** 256 random bits in the cookie `ccards_refresh` (`HttpOnly`, `SameSite=Strict`, `Path=/api/auth`, 7 days, `Secure` unless `ccards.auth.cookie-secure` is false, as in the `local` profile because Safari drops `Secure` cookies on `http://localhost`). It never appears in a body. Only its SHA-256 is stored, in `refresh_token` (`V8`). Why the cookie needs no CSRF token is under "Security hardening".
- **Rotation and reuse:** every refresh uses up the presented token and sets a new one in the same family (one family per login). A used token that comes back means it was copied: the whole family is deleted, so that login has to start over; other logins of the user keep working. Two refreshes with the same token at once are serialised by a row lock, and the second counts as reuse.
- **Logout:** `POST /api/auth/logout` deletes the cookie's family and clears the cookie; `204`, also without a cookie.
- **Failures:** an unknown e-mail, a wrong password and an unverified account all give the same `401` "Invalid e-mail or password."; the account status is checked only after the password, so timing does not tell them apart either. A bad refresh token gives `401` and clears the cookie. A request to `/api/auth/me` without a valid token gives `401` with `WWW-Authenticate: Bearer`, in the usual problem format (`ProblemAuthenticationEntryPoint` hands it to `GlobalExceptionHandler`). A request that sends an invalid token to an open endpoint gets `401` too; without a token nothing changes.
- **Keys:** `ccards.jwt.public-key` and `ccards.jwt.private-key` take PEM locations (`file:...` or `classpath:...`; an X.509 public key and a PKCS#8 private key). Set both or neither: without them the API generates a key pair at startup and logs a warning, so locally every restart logs everyone out. No key is committed. To create a pair:

```sh
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out jwt.key
openssl pkey -in jwt.key -pubout -out jwt.pub
```

- `LoginApiTests` (Testcontainers) cover the whole flow; `AuthenticationServiceTests` cover rotation and reuse with a fixed `Clock`.

```sh
curl -i -c cookies.txt -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"tom@example.com","password":"correct horse 42"}'
curl -i localhost:8080/api/auth/me -H "Authorization: Bearer <accessToken>"
curl -i -b cookies.txt -c cookies.txt -X POST localhost:8080/api/auth/refresh
curl -i -b cookies.txt -X POST localhost:8080/api/auth/logout
```

### Password reset

A person who forgot their password asks for a one-time link by e-mail and chooses a new password with it (code: `AuthController` -> `PasswordResetService`, mail in `PasswordResetMailer`).

- **`POST /api/auth/forgot-password`** with `{"email": "..."}` answers `202` with an empty body for every well-formed address; a missing or malformed one gives `400` naming `email`. Only an `ACTIVE` account gets a mail; unknown and unverified addresses get nothing. A new request makes earlier links of the account stop working.
- **The mail** links to `<ccards.web-base-url>/reset-password?token=...` (template `templates/mail/reset-password.html`). Like the verification mail it is sent off the request thread (`@Async`, enabled on `ApiApplication`), after the commit, so the answer is as fast for a registered address as for an unknown one. A failed send is logged without the token.
- **Tokens** work like verification tokens (32 random bytes, only the SHA-256 stored, in `password_reset_token`, `V10`) but expire after 1 hour.
- **`POST /api/auth/reset-password`** with `{"token": "...", "password": "..."}` answers `204`, stores the new password (same rules as registration) and deletes every refresh token of the user, so every device has to log in again. It also raises the user's `password_version` (`V11`); each refresh token records the version it was issued under and a refresh with an older one is refused, so a login or refresh that races the reset cannot slip a token past the delete. Access tokens already issued stay valid until they expire (at most 15 minutes). An unknown, expired, used or replaced token gives one `400` problem; a missing field or a weak password gives `400` with `errors` naming it, and the token stays usable.
- `PasswordResetApiTests` (Testcontainers) cover the flow and wait for the asynchronous mail; `PasswordResetServiceTests` cover the token rules with a fixed `Clock`.

```sh
curl -i -X POST localhost:8080/api/auth/forgot-password -H 'Content-Type: application/json' -d '{"email":"tom@example.com"}'
# Copy the token from the mail in Mailpit (http://localhost:8025)
curl -i -X POST localhost:8080/api/auth/reset-password -H 'Content-Type: application/json' \
  -d '{"token":"<token>","password":"new password 42"}'
```

### Login in the web app

The web app (`apps/web`) uses the endpoints above through `core/auth`; there is no API change.

- **Pages:** `/login` and `/register` (`features/account`). Registration ends with a "check your inbox" message; the link in the mail opens `/verify-email`. A refused login shows one message (wrong password and unverified account look the same to the API) with a link to request a new verification mail.
- **Password reset:** the login page links to `/forgot-password` (behind `guestGuard`), which asks for the address and then shows the same "if an account exists" message for every address. The link in the mail opens `/reset-password` (open, like `/verify-email`), which asks for the new password and then links to `/login`; an invalid or expired link offers to request a new one (`features/account/reset-password`).
- **Session:** `AuthStore` keeps the access token in a signal, in memory only: nothing goes to web storage, and a reload loses it. On start the app initializer calls `POST /api/auth/refresh`, which the browser answers with the `ccards_refresh` cookie, so a reload keeps you logged in. A 401 there only means "logged out".
- **Interceptor:** `authInterceptor` adds `Authorization: Bearer ...` to relative `/api/` calls except those under `/api/auth/`. On a 401 it refreshes once and repeats the call; calls that fail together share one refresh, because a refresh token works once. If the refresh fails the session ends and the app goes to `/login?returnUrl=...`. The same happens, with a message, when the refresh returns another account: tabs share the refresh cookie, so after someone else logs in in another tab it is theirs, and this tab must not carry on as that person. It comes after `errorInterceptor`, so a call that succeeds after a renewal shows no error.
- **Guards:** the routes under `/cards` need a login (`authGuard`); `/login` and `/register` send a logged-in person to `/cards` (`guestGuard`). `/verify-email` is open. The guards only shape the UI; the API itself refuses card requests without a token.
- **Barcode image:** the checkout page fetches the barcode through the API client as a blob and shows it from an object URL, because a plain `<img src>` cannot send the `Authorization` header.
- **Local development:** the cookie is `Secure` unless `ccards.auth.cookie-secure` is false, which the `local` profile sets, so run the API with that profile; `nx serve web` proxies `/api` to it.

## Security hardening

### Rate limits

The public auth endpoints are limited with [Bucket4j](https://github.com/bucket4j/bucket4j) (package `ratelimit`). Over a limit the answer is a `429` problem with `Retry-After` in seconds.

| Setting (`ccards.rate-limits.*`) | Counts per                                                       | Default       |
| -------------------------------- | ---------------------------------------------------------------- | ------------- |
| `auth-per-ip`                    | client address: all public auth calls except refresh and logout  | 30 per 15 min |
| `session-per-ip`                 | client address: refresh (every page load) and logout             | 120 per min   |
| `login-per-email`                | e-mail address: login attempts, successful or not, from anywhere | 10 per 15 min |
| `mail-per-email`                 | e-mail address: verification and reset mails together            | 5 per hour    |

- Each has a `capacity` and a `period`; used capacity comes back evenly over the period. Override them like any Spring property, for example `CCARDS_RATELIMITS_LOGINPEREMAIL_CAPACITY=20`.
- New endpoints under `/api/auth` fall under `auth-per-ip` by themselves (`ClientRateLimitConfig`). The limits per e-mail address are applied in the services, before the address is looked up, so they are the same for unknown addresses.
- An IPv6 client is its /64 network.
- **Behind a reverse proxy** every request seems to come from the proxy, so all visitors would share one limit. Set `SERVER_REQUEST_HEADER_FORWARDED_STRATEGY=web-server` there: Tomcat then takes the client address from `X-Forwarded-For`, but only when the request comes from a private address. Do not set it when clients can reach the API directly from such an address. By default the header is ignored, because anyone can send it.
- Counts are in memory: a restart clears them, and several instances would each count on their own.
- Someone who keeps guessing for an address can use up its login limit, so its owner may have to wait for a free attempt (one every 90 seconds). Sessions that are already logged in are not affected.

### Deny by default

`SecurityConfig` lists the public paths; everything else needs an access token. An unknown path therefore gives `401` without a token and `404` with one. In the contract `bearerAuth` is required at the top level and public operations have `security: []`. To add a public endpoint, change both: `ContractSecurityTests` fails when they differ.

### Headers, CORS and CSRF

- **Headers:** every API response has a Content-Security-Policy (own resources only, no framing; inline styles and `data:` images are allowed for Swagger UI) and `Referrer-Policy: no-referrer`, next to Spring Security's defaults (`nosniff`, `X-Frame-Options: DENY`, no caching, HSTS over HTTPS). They do not cover the pages of the web app: whatever hosts those (CC-37) must set its own. If that includes a Permissions-Policy, keep `camera=(self)`, which scanning a card needs.
- **CORS:** there is none on purpose. The web app and the API share an origin (`nx serve web` proxies `/api`), so browsers may refuse every other origin. If the web app ever moves to another origin, allow exactly that one, and note that the refresh cookie is `SameSite=Strict`.
- **CSRF:** access tokens are sent in a header that a foreign page cannot set, so only the refresh cookie could be abused. It is `SameSite=Strict`, so browsers do not send it on requests from other sites, and it is limited to `/api/auth`. The endpoints that take a body accept only JSON, which a foreign page cannot send without a CORS preflight, and that is refused. What remains is a page on a sibling subdomain, which counts as the same site: it could trigger a refresh or a logout but never read the new token. Hence no CSRF tokens; revisit this before hosting untrusted content on a sibling subdomain.

## Scanning a card with the camera

"Scan barcode" on the card form (`features/cards/card-scan`) reads the card number and barcode type with the camera and fills them in; saving stays a separate step.

- **Decoders:** the browser's `BarcodeDetector` is used only when it knows all five card types (Chrome on Android). Every other browser, including iOS Safari, gets [zxing-js](https://github.com/zxing-js/library), which is downloaded the first time someone scans there.
- **Privacy:** frames are read on the device and never sent or stored. The camera turns off when the dialog closes.
- **HTTPS only:** browsers give a page the camera only on `https://` or `http://localhost`. To try it on a phone, serve the app over HTTPS (for example through a tunnel); on `http://<your-ip>:4200` the dialog says that no camera is available. If the app ever sends a `Permissions-Policy` header, it must allow `camera=(self)`.

## Card write API

`POST /api/cards`, `PATCH /api/cards/{id}` and `DELETE /api/cards/{id}` (contract: `libs/api-contract/openapi.yaml`, code: `CardController` -> `CardService`).

- **Create:** `201` with `Location` and the card, including its `id` and `version`. The card belongs to the logged-in user; an `ownerId` in the body is ignored.
- **Update is a JSON Merge Patch** ([RFC 7396](https://www.rfc-editor.org/rfc/rfc7396)), sent as `application/merge-patch+json`: a field you leave out keeps its value, `null` clears `color` or `note`, and `version` (from your last read) is required. Unknown fields, a wrong type or a blank required field give `400`; plain `application/json` gives `415`.
- **Concurrent edits:** the `version` must equal the stored one, otherwise `409` and nothing changes. A successful update returns the next version.
- **Card number:** `EAN_13`, `EAN_8` and `UPC_A` need 13, 8 and 12 digits with a correct check digit; `CODE_128` and `QR_CODE` take any non-blank text (the rule is `@ValidCardNumber` in `com.ccards.api.service`). A patch is validated after merging, so changing only `barcodeType` re-checks the stored number.
- **Needs a database:** the card beans are only created when `spring.datasource.url` is set (the `local` profile does), so the default profile still starts without a database and simply has no `/api/cards`.
- **Delete:** `204`; an unknown id gives `404` (also for `PATCH`).

```sh
TOKEN=$(curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"tom@example.com","password":"correct horse 42"}' \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["accessToken"])')
CARD_ID=$(curl -s -X POST localhost:8080/api/cards -H "Authorization: Bearer ${TOKEN}" -H 'Content-Type: application/json' \
  -d '{"name":"Groceries","store":"Delhaize","cardNumber":"4006381333931","barcodeType":"EAN_13"}' \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])')
curl -i -X PATCH "localhost:8080/api/cards/${CARD_ID}" -H "Authorization: Bearer ${TOKEN}" \
  -H 'Content-Type: application/merge-patch+json' -d '{"version":0,"note":null,"name":"Renamed"}'
```

## Cards per user

Every card belongs to one user, and a user only sees and changes their own cards.

- **A token is required:** every `/api/cards` endpoint answers `401` with `WWW-Authenticate: Bearer` without a valid access token.
- **The owner comes from the token:** `CardController` reads the user id (the token's `sub`) with `CurrentUser` and passes it to every `CardService` call. `@AuthenticationPrincipal` would need a parameter on the handler method, which the generated interfaces do not have.
- **Another user's card does not exist for you:** every `LoyaltyCardRepository` lookup and change takes the owner, so reading, changing, using, (un)marking or fetching the barcode of someone else's card gives the same `404` as an unknown id, and does not reveal which ids exist. Do not use the inherited owner-blind `findById` / `findAll` for card access.
- **Cards from before login:** `V9__assign_cards_to_first_user.sql` gave every card that still had the old placeholder owner `00000000-0000-0000-0000-000000000001` to the earliest registered `ACTIVE` user (unverified sign-ups are skipped). If no active user existed yet, those cards keep the placeholder and nobody sees them; register, then reassign them by hand: `update loyalty_card set owner_id = '<your user id>' where owner_id = '00000000-0000-0000-0000-000000000001';`
- `CardOwnershipApiTests` (Testcontainers) covers two users against every card endpoint.

## Continuous integration

`.github/workflows/ci.yml` runs on every pull request and on every push to `main`. It installs Node (from `.nvmrc`) and Java 21, then runs lint, test and build for the **affected** projects only:

```sh
npx nx affected -t lint test build   # what CI runs
npx nx run-many -t lint test build --all   # everything, regardless of changes
```

Locally, `affected` compares against `main` by default. Changes to shared files (`package.json`, `nx.json`, `.nvmrc`, `.github/workflows/`, ...) affect every project. A change that touches no project (for example only `README.md`) passes without running any task. `api` has no lint target yet (Java lint is not set up); it is covered by test and build. The runner has Docker, so `FlywayMigrationTests` run in CI instead of being skipped. Before the Nx run, CI downloads the OpenAPI generator JAR once (`npx openapi-generator-cli version`) and caches it keyed on `openapitools.json`, so parallel tasks never race on that download. Likewise it installs the Maven distribution for the API once (`./mvnw -v` in `apps/api`, up to 3 attempts) and caches `~/.m2/wrapper` keyed on `apps/api/.mvn/wrapper/maven-wrapper.properties`: the Maven Wrapper downloads that distribution with a single `wget` attempt, and `setup-java`'s Maven cache only covers `~/.m2/repository`, so without this every run fetched it from Maven Central and a transient error failed `api:build`.

The single job is named `CI`. That name is the required status check on `main`; do not rename it without updating the protection rule. Branch protection is a repository setting (needs admin rights) and was applied once with:

```sh
gh api -X PUT repos/tclaes/ccards/branches/main/protection --input - <<'EOF'
{
  "required_status_checks": { "strict": false, "contexts": ["CI"] },
  "enforce_admins": false,
  "required_pull_request_reviews": { "required_approving_review_count": 0 },
  "restrictions": null,
  "allow_force_pushes": false,
  "allow_deletions": false
}
EOF
```

The `CI` check must have run at least once before it can be required. To remove the rule: `gh api -X DELETE repos/tclaes/ccards/branches/main/protection`.

## API contract (OpenAPI)

`libs/api-contract/openapi.yaml` is the single source of truth for the HTTP API. **Edit that file, never generated code.** Both sides are generated from it during the build and nothing generated is committed:

- **Backend:** `./mvnw` runs `openapi-generator-maven-plugin` (`spring`, `interfaceOnly`) into `apps/api/target/generated-sources/openapi`. Interfaces are in `com.ccards.api.generated.api`, DTOs in `com.ccards.api.generated.model`. A controller implements the generated interface, so a contract change that the code does not follow fails to compile. (`GET /api/health` is served by Actuator, so `HealthApi` has no implementer.)
- **Frontend:** `libs/api-client` holds a `typescript-angular` client generated into `libs/api-client/src/generated/` (git-ignored). Import it as `@ccards/api-client`. `web` build/test/serve/lint run `api-client:codegen` first.
- **Docs:** Swagger UI at http://localhost:8080/swagger-ui, rendering the contract file.
- **Cards:** `GET /api/cards?page=&size=&sort=` (one page of cards, `size` 1-100, default 20; `sort` is `name` (default), `lastUsed` (never used last) or `mostUsed`, ties ordered by name, favorites first in every order, anything else a 400) and `GET /api/cards/{id}` (404 problem details for an unknown id). Entities (`LoyaltyCard`) never leave the service: the controller maps them to the generated `Card` DTO with MapStruct (`CardMapper`), which also keeps `ownerId` off the wire.
- **Favorites:** `PUT /api/cards/{id}/favorite` marks a card and `DELETE /api/cards/{id}/favorite` removes the mark. Both answer 204, also when nothing changes, and 404 for an unknown card. `PATCH` does not accept `favorite`.
- **Usage:** `POST /api/cards/{id}/usage` counts one use of a card (204, 404 for an unknown card).
- **Auth:** `POST /api/auth/register` (`201` with `UserResponse`, `400` with the violated fields, `409` for a registered e-mail), `POST /api/auth/verify-email` (`204`, `400` for a missing or unusable token) and `POST /api/auth/resend-verification` (`202`, `400` for a missing or malformed e-mail); see "E-mail verification". `POST /api/auth/forgot-password` (`202`, `400`) and `POST /api/auth/reset-password` (`204`, `400` for a missing field, a weak password or an unusable token); see "Password reset". `POST /api/auth/login` (`200` with `AccessTokenResponse` and the refresh cookie, `400`, `401`), `POST /api/auth/refresh` (`200`, `401`), `POST /api/auth/logout` (`204`) and `GET /api/auth/me` (`200` with `UserResponse`, `401`); see "Login and tokens". The public ones can also answer `429`; see "Rate limits". `UserMapper` maps the `User` entity to `UserResponse`, which has no password fields, so the hash cannot leak.
- **Barcode:** `GET /api/cards/{id}/barcode?format=png|svg` (default `png`) draws the card number as its `barcodeType` (EAN-13, EAN-8, UPC-A, Code 128, QR) with ZXing, in `BarcodeService`. The response has an `ETag` (`"<card version>-<format>"`) and `Cache-Control: no-cache, private`, so a repeat request with `If-None-Match` gets 304 without rendering. An unknown `format` is a 400, an unknown card a 404, and a number its type cannot encode (for example non-ASCII in Code 128) a 422.

```sh
npx nx validate api-contract   # lint the contract; codegen depends on it
npx nx codegen api-client      # regenerate the TypeScript client (Nx cache keyed on the contract)
```

The generators need a JDK (already required for `apps/api`); the generator JAR is downloaded on first use, pinned in `openapitools.json`. The target is called `codegen` because `nx generate` is a built-in Nx command.

## Error handling

Every failed API request answers with `application/problem+json` ([RFC 9457](https://www.rfc-editor.org/rfc/rfc9457)): `title`, `status`, `detail`, `instance` (`type` is omitted, meaning `about:blank`). Validation failures (400) add `errors: [{field, message}]`, one entry per violated field. Unexpected exceptions become a generic 500; the details are only logged. The shapes are defined in `libs/api-contract/openapi.yaml` (`Problem`, `ValidationProblem`, `FieldViolation`), and the handler is `GlobalExceptionHandler` in `apps/api`.

To test a new endpoint's failures, copy a case from `ErrorHandlingTests` (it uses the test-only `ErrorTestController`, which is not part of the app).

In the web app an HTTP interceptor (`core/http/error.interceptor.ts`) shows every failed call through `NotificationService`; the messages render in `<app-notification-host>`, disappear after 8 seconds (paused while hovered or focused) and can be dismissed. A caller that shows its own error opts out per request:

```ts
http.post('/api/cards', body, {
  context: new HttpContext().set(SKIP_ERROR_NOTIFICATION, true),
});
```

## Specs

Behavior and planned changes are tracked with [OpenSpec](https://github.com/Fission-AI/OpenSpec) in `openspec/`.
