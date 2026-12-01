# Tasks

## 1. Contract

- [x] 1.1 Add the `Auth` tag, `POST /api/auth/register` (`registerUser`, 201/400/409/500), `RegisterRequest` (`email`, `password`, rules in the descriptions only so the service can report every invalid field together) and `UserResponse` (`id`, `email`) to `libs/api-contract/openapi.yaml`; verify `npx nx run api-contract:validate` passes and the generated `AuthApi` (Java) and web client expose the operation

## 2. Storage

- [x] 2.1 Add `spring-boot-starter-security` (and its test starter) to `apps/api/pom.xml` and the permit-all `SecurityConfig` (CSRF off, stateless, no basic or form login); verify the existing `CardApiTests`, `HealthEndpointTests` and `SwaggerUiTests` still pass unchanged and no generated password is logged
- [x] 2.2 Add Flyway `V6__create_users.sql` (`users` with unique index on `lower(email)`, status check constraint, `created_at`/`updated_at`; `user_role` with role check constraint) and the `User`, `UserStatus`, `UserRole` and `UserRepository` types with audit timestamps; verify repository tests on PostgreSQL cover the `user-persistence` scenarios (round trip, timestamps, duplicate e-mail in two letter cases, missing fields, unknown status, several roles, lookup by e-mail) and `FlywayMigrationTests` still passes

## 3. Registration

- [x] 3.1 Add the `@ValidPassword` constraint and validator in `service`; verify unit tests cover 11 and 12 characters, 72 and 73 bytes (including a multi-byte character), letters only, digits only and a null value
- [x] 3.2 Add the `PasswordEncoder` bean, `UserService.register` (trim and lower-case the e-mail, `existsByEmail` check, hash, role `USER`, status `PENDING_VERIFICATION`, `saveAndFlush`) and `EmailAlreadyRegisteredException` including the unique-index race translation; verify service tests cover success, hash differs from the password and matches it, duplicate in another letter case, and the race path
- [x] 3.3 Add `UserMapper`, `AuthController.registerUser` (201) and the 409 mapping in `GlobalExceptionHandler`; verify controller tests cover 201 with only `id` and `email`, 400 listing `email` and `password` together, 409 as a problem response, an empty body, and an unauthenticated call succeeding
- [x] 3.4 Add the `UserDetailsService` in the new `security` package (authorities `ROLE_<role>`, enabled only for `ACTIVE`, `UsernameNotFoundException` for an unknown e-mail, lookup in any letter case) with its `package-info.java`; verify tests cover a known user, an unknown user, a `PENDING_VERIFICATION` user being disabled and an `ADMIN` role
- [x] 3.5 Add one end-to-end test that registers over HTTP against the Testcontainers database and checks the stored row has a BCrypt hash and role `USER`, plus a test that two parallel registrations of one e-mail end as 201 and 409 with one row

## 4. Docs and check

- [x] 4.1 Document the user model, the password rules and the permit-all security chain (what CC-18/CC-19 will change) in the README and in `docs/ARCHITECTURE.md` (the `security` package); verify the documented steps match the code
- [x] 4.2 Run `npx nx run-many -t lint test build` for `api` and `web` (the web build compiles the regenerated client)
- [x] 4.3 Run the API against the local stack (`docker compose up -d`), call `POST /api/auth/register` with curl for a valid user, a duplicate, a weak password and a malformed e-mail, and verify 201, 409, 400 and 400 and that the database holds exactly one BCrypt hash for the user
