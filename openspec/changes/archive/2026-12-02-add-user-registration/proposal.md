# Proposal

## Why

Every card already has an `owner_id`, but it points at a placeholder (`ccards.default-owner-id`) because no users exist. The auth epic (verification, login, per-user cards, sharing) all build on a user account, so the account and a way to create it have to come first. Issue #16 (CC-16).

## What Changes

- Add a `User` entity and a `users` table (Flyway migration): unique e-mail, password hash, status and roles.
- Add `POST /api/auth/register`: validates the input, hashes the password with BCrypt through a `PasswordEncoder` and stores a new user with role `USER` and status `PENDING_VERIFICATION`. It answers `201` with the new user's `id` and `email`, never the hash.
- Validate the password (at least 12 characters and at most 72 UTF-8 bytes, with at least one letter and one digit) and the e-mail format. Violations are reported field by field in the existing problem-detail format.
- Reject an e-mail that is already registered with `409` (compared case-insensitively; e-mails are stored lower-cased).
- Add Spring Security (`spring-boot-starter-security`) with a `PasswordEncoder` bean and a `UserDetailsService` that loads a user by e-mail. The filter chain permits every request for now, so the existing API behaves as before; CC-18 and CC-19 lock it down.
- Extend `libs/api-contract/openapi.yaml` with the register operation and its request and response schemas.
- Out of scope: e-mail verification (CC-17, which will move users to `ACTIVE`), login and tokens (CC-18), linking cards to users (CC-19), Angular screens (CC-20), rate limiting (CC-22). `loyalty_card.owner_id` and the default owner stay as they are.

## Capabilities

### New Capabilities
- `user-persistence`: how users are stored: id, unique e-mail, password hash, status, roles and the rules the database enforces.
- `user-registration-api`: the `POST /api/auth/register` endpoint: input rules, password hashing, duplicate handling and what the response exposes.

### Modified Capabilities

None. Existing endpoints keep their behaviour, so no existing requirement changes.

## Impact

- `apps/api`: new `User`, `UserRole`/`UserStatus`, `UserRepository`, `UserService`, `AuthController`, `SecurityConfig` and a `UserDetailsService`. A new `EmailAlreadyRegisteredException` is mapped to `409` in `GlobalExceptionHandler`.
- Database: new migration `V6__create_users.sql`.
- Dependencies: `spring-boot-starter-security` (and its test starter). Adding it secures all endpoints by default, so the explicit permit-all chain is required to keep the card API, Swagger UI and `/api/health` reachable.
- `libs/api-contract/openapi.yaml`: new `Auth` tag, `registerUser` operation and schemas. The generated Java interfaces and TypeScript client pick it up at build time.
- Known trade-off: the `409` reveals that an e-mail is registered. Accepted for now; CC-17 and CC-22 are the places to revisit it.
