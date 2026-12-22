# password-reset Specification

## Purpose

Lets a user who forgot their password set a new one through a one-time link sent to their verified address, without revealing which addresses have an account, and ends every login of the user once the password is changed.

## Requirements

### Requirement: A reset link can be requested without revealing whether an account exists
The API SHALL accept `POST /api/auth/forgot-password` with an `email`, without authentication, and SHALL answer `202` with an empty body for every well-formed address. The address SHALL be trimmed and compared without regard to letter case. Only an `ACTIVE` account SHALL get an e-mail; unknown addresses and accounts that still wait for verification get nothing, and the answer SHALL NOT differ.

#### Scenario: Active account
- **WHEN** a client requests a reset for the address of an `ACTIVE` account
- **THEN** the response is 202 and one e-mail is sent to that address with a link of the form `<web app>/reset-password?token=<token>`

#### Scenario: Unknown address
- **WHEN** a client requests a reset for an address that is not registered
- **THEN** the response is 202 with the same body and no e-mail is sent

#### Scenario: Account not verified yet
- **WHEN** a client requests a reset for an account that is `PENDING_VERIFICATION`
- **THEN** the response is 202 and no e-mail is sent

#### Scenario: Address in another case
- **WHEN** a client requests a reset for ` TOM@Example.com ` and `tom@example.com` is `ACTIVE`
- **THEN** the e-mail is sent to `tom@example.com`

#### Scenario: Malformed address
- **WHEN** a client requests a reset for `not-an-email` or without an `email`
- **THEN** the response is 400 with `errors` naming `email` and no e-mail is sent

### Requirement: The reset e-mail does not slow down the answer
The system SHALL send the reset e-mail after the request's transaction has committed and outside the request thread, so the response time does not depend on whether an e-mail is sent. A failed send SHALL be logged without the token and SHALL NOT be retried.

#### Scenario: Mail server is down
- **WHEN** a reset is requested for an `ACTIVE` account and the mail cannot be sent
- **THEN** the response is still 202 and the failure is logged without the token

### Requirement: Reset tokens are unguessable, stored as a hash and valid for one hour
Each reset token SHALL come from at least 256 bits of secure randomness and be safe in a URL. The system SHALL store only a one-way hash of it. A token SHALL expire 1 hour after it is issued. Requesting a new reset SHALL make the account's earlier reset tokens unusable.

#### Scenario: Only a hash is stored
- **WHEN** a reset token is issued
- **THEN** the stored value differs from the token in the e-mail

#### Scenario: Just before expiry
- **WHEN** a token is used 59 minutes after it was issued
- **THEN** the reset succeeds

#### Scenario: After expiry
- **WHEN** a token is used more than 1 hour after it was issued
- **THEN** the reset is rejected as invalid and the password is unchanged

#### Scenario: Replaced token
- **WHEN** a second reset is requested and the token from the first e-mail is used
- **THEN** the reset is rejected as invalid

### Requirement: A valid token sets a new password once
The API SHALL accept `POST /api/auth/reset-password` with a `token` and a `password`, without authentication. The password SHALL follow the registration rules. For a valid token it SHALL store the new password as a one-way hash, make every reset token of the user unusable and respond 204. An unknown, expired, used or replaced token SHALL give one and the same 400 problem, without telling which.

#### Scenario: Valid token
- **WHEN** a client resets with the token from the e-mail and `new password 42`
- **THEN** the response is 204, logging in with `new password 42` succeeds and logging in with the old password fails

#### Scenario: Second use
- **WHEN** a client uses a token that was already used
- **THEN** the response is 400 and the password is unchanged

#### Scenario: Unknown token
- **WHEN** a client resets with a token that was never issued
- **THEN** the response is 400 with the same problem as for an expired token

#### Scenario: Weak password
- **WHEN** a client resets with a valid token and `short1`
- **THEN** the response is 400 with `errors` naming `password`, the password is unchanged and the token can still be used

#### Scenario: Missing token
- **WHEN** a client resets without a `token`
- **THEN** the response is 400 with `errors` naming `token`

### Requirement: A reset ends every login of the user
After a successful reset the system SHALL revoke all refresh tokens of the user, so every device has to log in again with the new password. A refresh token issued under the password from before the reset SHALL be refused, even if it was issued while the reset ran.

#### Scenario: Refresh after a reset
- **WHEN** a user who is logged in on a device resets the password, and that device then refreshes its tokens
- **THEN** the refresh is rejected with 401

#### Scenario: A refresh racing the reset
- **WHEN** a device refreshes its tokens while the reset of the same user is running, and gets a new refresh token
- **THEN** that new refresh token is rejected with 401 on its next use

#### Scenario: Other users stay logged in
- **WHEN** one user resets the password
- **THEN** the refresh tokens of other users still work
