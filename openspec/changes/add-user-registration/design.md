# Design

## Context

The API has controllers, services and repositories, with the schema owned by Flyway (V1-V4) and Hibernate only validating. Spring Security is not on the classpath yet, and cards carry a placeholder `owner_id` from `ccards.default-owner-id`. Controllers implement interfaces generated from `libs/api-contract/openapi.yaml`, and failures become problem details in `GlobalExceptionHandler`. See proposal.md for scope.

## Goals / Non-Goals

**Goals:**
- A `User` that later issues (verification, JWT login, per-user cards) can extend without reworking the table.
- Registration that follows the existing layering, contract-first flow and error format.
- Spring Security wired in the smallest way that teaches `PasswordEncoder` and `UserDetailsService`, without changing how current endpoints behave.

**Non-Goals:**
- No authentication of requests, tokens, sessions or CSRF handling; CC-18 designs those.
- No foreign key from `loyalty_card.owner_id` to `users`; CC-19 does that together with data handling for the placeholder owner.

## Decisions

**Entity in the `repository` package, like `LoyaltyCard`.** `User` (table `users`, because `user` is reserved in PostgreSQL), `UserStatus`, `UserRole` and `UserRepository` sit next to the card types. The service returns the entity and the controller maps it to the generated response DTO with a MapStruct `UserMapper`, so the hash never reaches HTTP types.

**Roles in a join table, status and roles stored by name.** `user_role (user_id, role)` with a check constraint, mapped with `@ElementCollection` and `@Enumerated(STRING)`. Alternative: a comma-separated column. Rejected: no constraint, awkward to query when CC-19 or an admin feature needs "all admins". A role table with its own entity was rejected as YAGNI: there are two fixed roles and no role management.

**Case-insensitive uniqueness through lower-case storage plus a unique index on `lower(email)`.** The service trims and lower-cases before saving, and the index guarantees it for any writer. Alternative: `citext`. Rejected: it needs an extension and the lower-case index works on plain PostgreSQL. `findByEmail` queries the normalised value.

**Duplicate detection in two steps.** The service checks `existsByEmail` first, which gives the normal 409 without noise. It then saves with `saveAndFlush` and translates a `DataIntegrityViolationException` on the unique index into the same `EmailAlreadyRegisteredException`, so two simultaneous requests still end as 201 and 409 and not 500. `GlobalExceptionHandler` maps the exception to 409.

**BCrypt through a `BCryptPasswordEncoder` bean.** The issue allows BCrypt or Argon2. BCrypt needs no extra library, is the Spring Security default and its salt is built in. Argon2 would add BouncyCastle for no benefit here. The encoder stays behind the `PasswordEncoder` interface, so switching later (or `DelegatingPasswordEncoder` for a hash migration) does not touch the registration code. BCrypt ignores input beyond 72 bytes, so the password rule caps the length at 72 bytes (not characters) instead of silently truncating.

**Password rules as one custom constraint.** A `@ValidPassword` annotation (same pattern as `ValidCardNumber`) checks at least 12 characters, at most 72 bytes, at least one letter and one digit, and reports a single `password` error with a message that names the rules. The contract describes the rules in text but has no `minLength`, `maxLength` or `format` on the request: those make the generated DTO reject the body before the service runs, so a request with a bad e-mail and a short password would report only one of them. The service validates every field together, which also lets it trim the e-mail first. No common-password list or complexity beyond this: KISS, and CC-22 is the place for hardening.

**Spring Security with an explicit permit-all chain.** Adding the starter secures everything and generates a console password, which would break the card API, Swagger UI and `/api/health`. A `SecurityFilterChain` permits all requests, disables CSRF (the API is stateless and has no cookies yet), HTTP basic and form login, and uses stateless sessions. A `UserDetailsService` bean that loads by e-mail replaces Boot's in-memory user, so no generated password exists. It maps `User` to Spring's `UserDetails` with authorities `ROLE_<role>` and `enabled` true only for `ACTIVE` users. CC-18 swaps `permitAll` for rules and adds the token filter.

**Package for the security code.** `SecurityConfig` and `UserDetailsService` live in a new `com.ccards.api.security` package that depends on `repository`, with a `package-info.java` like the other packages. Controllers and services do not depend on it, except that `UserService` takes the `PasswordEncoder` bean.

**Response is `{id, email}` only.** The 201 body holds just those two fields. No status or roles: the client cannot act on them yet and exposing them later is an additive contract change.

## Risks / Trade-offs

- [The 409 tells an attacker which e-mails are registered] → Accepted for the MVP; verification (CC-17) and rate limiting (CC-22) are where enumeration is handled. Documented in the proposal.
- [Users stay `PENDING_VERIFICATION` forever until CC-17 lands, and `enabled` is false for them] → Nothing logs in until CC-18, so there is no visible effect; CC-17 adds the transition. The mapping in `UserDetailsService` is covered by tests so CC-18 inherits the rule.
- [Permit-all can be mistaken for "secured" once Spring Security is present] → The config class says so in a comment, the README section states it, and CC-19/CC-18 own the change.
- [A bug in lower-casing would let duplicates in] → The `lower(email)` unique index is the backstop, covered by a database test.
- [Concurrency test needs a real database] → It runs against the Testcontainers PostgreSQL that the repository tests already use.

## Migration Plan

`V6__create_users.sql` only adds tables; nothing existing changes and no data moves. Rollback is dropping `user_role` and `users`. The placeholder card owner keeps working because `owner_id` has no foreign key.
