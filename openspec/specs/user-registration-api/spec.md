# user-registration-api Specification

## Purpose
Lets a new person create an account through the API. It covers the input rules, how the password is protected, what happens with duplicate e-mails and what the response reveals.

## Requirements

### Requirement: Register a user
The API SHALL accept `POST /api/auth/register` with an `email` and a `password` and, when both are valid, create a user with role `USER` and status `PENDING_VERIFICATION`, send that user a verification e-mail, and respond 201 with the new user's `id` and `email`.

#### Scenario: Successful registration
- **WHEN** a client registers with a valid e-mail and a valid password
- **THEN** the response is 201 with the user's `id` and `email`, and the user exists with status `PENDING_VERIFICATION` and role `USER`

#### Scenario: Registration sends a verification e-mail
- **WHEN** a client registers with a valid e-mail and a valid password
- **THEN** a verification e-mail is sent to the registered address

#### Scenario: Registration needs no authentication
- **WHEN** a client that is not logged in registers
- **THEN** the request is processed normally

### Requirement: The password is never stored or returned in plain text
The system SHALL store only a salted one-way hash of the password, created through a `PasswordEncoder`, and SHALL NOT return the password or its hash in any response or log it.

#### Scenario: Only a hash is stored
- **WHEN** a user registers with a password
- **THEN** the stored value differs from the password and the encoder confirms that it matches the password

#### Scenario: Same password, different hash
- **WHEN** two users register with the same password
- **THEN** their stored hashes differ

#### Scenario: Response hides credentials
- **WHEN** a registration succeeds
- **THEN** the response body contains no `password` or `passwordHash` field

### Requirement: Password rules are validated
The API SHALL reject a password that is shorter than 12 characters, longer than 72 bytes, or that lacks a letter or a digit, with 400 and an `errors` entry for `password`.

#### Scenario: Too short
- **WHEN** a client registers with an 11-character password
- **THEN** the response is 400, `errors` names `password` and no user is created

#### Scenario: Too long
- **WHEN** a client registers with a password longer than 72 bytes
- **THEN** the response is 400 and `errors` names `password`

#### Scenario: No digit or no letter
- **WHEN** a client registers with a password of 12 letters only, or of 12 digits only
- **THEN** the response is 400 and `errors` names `password`

#### Scenario: Boundary lengths are accepted
- **WHEN** a client registers with a valid password of exactly 12 characters, and another with exactly 72 bytes
- **THEN** both registrations succeed

### Requirement: The e-mail address is validated
The API SHALL reject a missing, blank or malformed `email`, or one longer than 254 characters, with 400 and an `errors` entry for `email`. All invalid fields of one request SHALL be reported together.

#### Scenario: Malformed e-mail
- **WHEN** a client registers with the e-mail `not-an-email`
- **THEN** the response is 400 and `errors` names `email`

#### Scenario: Missing fields
- **WHEN** a client registers with an empty body
- **THEN** the response is 400 and `errors` names both `email` and `password`

### Requirement: E-mail addresses are stored normalised
The system SHALL trim the e-mail and store it in lower case, so that the same address in a different letter case is the same account.

#### Scenario: Stored in lower case
- **WHEN** a client registers with `  Tom@Example.COM `
- **THEN** the response and the stored user have the e-mail `tom@example.com`

### Requirement: A registered e-mail cannot be registered again
The API SHALL reject a registration whose e-mail already belongs to a user, regardless of letter case, with 409 as a problem response, and SHALL leave the existing user unchanged.

#### Scenario: Duplicate e-mail
- **WHEN** a client registers with an e-mail that is already registered
- **THEN** the response is 409 as a problem response and still one user has that e-mail

#### Scenario: Duplicate in other letter case
- **WHEN** `tom@example.com` is registered and a client registers `TOM@example.com`
- **THEN** the response is 409

#### Scenario: Concurrent duplicates
- **WHEN** two requests register the same e-mail at the same time
- **THEN** one gets 201, the other gets 409 and exactly one user exists

### Requirement: Users can be loaded for authentication
The system SHALL provide a way to load a user's authentication details (e-mail, password hash and roles) by e-mail address, and SHALL report an unknown e-mail as "user not found".

#### Scenario: Known user
- **WHEN** authentication details are loaded for a registered e-mail
- **THEN** the details carry that e-mail, the stored hash and the role `USER`

#### Scenario: Unknown user
- **WHEN** authentication details are loaded for an e-mail nobody registered
- **THEN** the lookup fails as "user not found"

### Requirement: Existing endpoints stay reachable
Adding user accounts SHALL NOT change who can use the existing endpoints: the card API, `/api/health` and Swagger UI SHALL keep responding to unauthenticated requests as before, until a later change secures them.

#### Scenario: Cards without login
- **WHEN** an unauthenticated client lists cards
- **THEN** the response is 200 as before

### Requirement: The registration endpoint is part of the API contract
The OpenAPI contract SHALL describe `POST /api/auth/register`, its request and response bodies and its 400, 409 and 500 responses, so the generated backend models and web client expose them as types.

#### Scenario: Contract describes registration
- **WHEN** a developer opens the contract
- **THEN** the operation, its request and response schemas and its error responses are defined
