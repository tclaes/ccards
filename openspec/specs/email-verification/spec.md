# email-verification Specification

## Purpose
Proves that a new user controls their e-mail address before the account becomes active. It covers the verification e-mail, the one-time token it carries, confirming that token and asking for a new one.

## Requirements

### Requirement: A verification e-mail is sent after registration
After a user is registered, the system SHALL send one e-mail to the registered address with a link to the web app's `/verify-email` page that carries a verification token. No e-mail SHALL be sent when the registration fails.

#### Scenario: Mail after registration
- **WHEN** a client registers `tom@example.com` successfully
- **THEN** one e-mail is sent to `tom@example.com` with a link of the form `<web app>/verify-email?token=<token>`

#### Scenario: No mail for a failed registration
- **WHEN** a registration is rejected with 400 or 409
- **THEN** no e-mail is sent

#### Scenario: Mail is visible locally
- **WHEN** a user registers while the API runs with the local profile
- **THEN** the verification e-mail can be read in Mailpit

### Requirement: Verification tokens are unguessable and stored as a hash
Each token SHALL be generated from at least 256 bits of secure randomness and be safe to use in a URL. The system SHALL store only a one-way hash of the token, never the token itself.

#### Scenario: Only a hash is stored
- **WHEN** a verification token is issued
- **THEN** the stored value differs from the token in the e-mail and cannot be used as a token itself

#### Scenario: Tokens differ
- **WHEN** two tokens are issued
- **THEN** they are different

### Requirement: A token is valid for 24 hours
A verification token SHALL expire 24 hours after it is issued.

#### Scenario: Just before expiry
- **WHEN** a token is confirmed 23 hours and 59 minutes after it was issued
- **THEN** the confirmation succeeds

#### Scenario: After expiry
- **WHEN** a token is confirmed more than 24 hours after it was issued
- **THEN** the confirmation is rejected as invalid and the user stays `PENDING_VERIFICATION`

### Requirement: Confirming a token activates the account
The API SHALL accept `POST /api/auth/verify-email` with a `token`, without authentication. For a valid token it SHALL set the user's status to `ACTIVE`, make the token unusable and respond 204.

#### Scenario: Valid token
- **WHEN** a client confirms the token from the verification e-mail
- **THEN** the response is 204 and the user's status is `ACTIVE`

#### Scenario: Active user can authenticate
- **WHEN** a user has confirmed their token
- **THEN** loading the user's authentication details reports the account as enabled

### Requirement: A token can be used only once
After a token has been confirmed, confirming it again SHALL be rejected as invalid.

#### Scenario: Second use
- **WHEN** a client confirms a token that was already confirmed
- **THEN** the response is 400 as a problem response

### Requirement: Invalid tokens are rejected without detail
The API SHALL answer an unknown, expired, already used or replaced token with 400 as a problem response, the same for every reason, and SHALL leave every user unchanged. A missing or blank `token` SHALL be rejected with 400 and an `errors` entry for `token`.

#### Scenario: Unknown token
- **WHEN** a client confirms a token that was never issued
- **THEN** the response is 400 as a problem response and no user changes

#### Scenario: Missing token
- **WHEN** a client confirms with an empty body
- **THEN** the response is 400 and `errors` names `token`

### Requirement: A new verification e-mail can be requested
The API SHALL accept `POST /api/auth/resend-verification` with an `email`, without authentication. When that address belongs to a user that is `PENDING_VERIFICATION`, it SHALL issue a new token, make that user's earlier tokens unusable and send a new verification e-mail.

#### Scenario: Pending user asks again
- **WHEN** a pending user requests a new verification e-mail
- **THEN** a new e-mail with a new token is sent, the new token activates the account and the earlier token is rejected

#### Scenario: Address in other letter case
- **WHEN** `tom@example.com` is pending and a client requests a new e-mail for ` TOM@Example.com `
- **THEN** a new e-mail is sent to `tom@example.com`

### Requirement: Requesting a new e-mail does not reveal accounts
The resend operation SHALL respond 202 with no body whether the address is unknown, pending or already active, and SHALL send no e-mail for an unknown or active address. The answer SHALL NOT wait for the e-mail to be sent. A missing or malformed `email` SHALL be rejected with 400 and an `errors` entry for `email`.

#### Scenario: Unknown address
- **WHEN** a client requests a new e-mail for an address nobody registered
- **THEN** the response is 202 and no e-mail is sent

#### Scenario: Already active
- **WHEN** an active user requests a new verification e-mail
- **THEN** the response is 202 and no e-mail is sent

#### Scenario: Malformed address
- **WHEN** a client requests a new e-mail for `not-an-email`
- **THEN** the response is 400 and `errors` names `email`

#### Scenario: Slow mail server
- **WHEN** a pending user requests a new e-mail while the mail server is slow
- **THEN** the 202 is returned before the e-mail has been handed to the mail server

### Requirement: Verification is part of the API contract
The OpenAPI contract SHALL describe `POST /api/auth/verify-email` and `POST /api/auth/resend-verification` with their request bodies and their success, 400 and 500 responses, so the generated backend interfaces and web client expose them.

#### Scenario: Contract describes verification
- **WHEN** a developer opens the contract
- **THEN** both operations, their request schemas and their responses are defined
