# Delta for email-verification

## MODIFIED Requirements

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
