# password-reset-page Specification

## Purpose

The web pages where a person asks for a password reset link and chooses a new password from that link, and the way to them from the login page.

## Requirements

### Requirement: The login page links to the password reset
The login page SHALL show a "Forgot your password?" link to `/forgot-password`.

#### Scenario: Link on the login page
- **WHEN** a person opens `/login`
- **THEN** the page has a link to `/forgot-password`

### Requirement: A person can ask for a reset link
The web app SHALL serve `/forgot-password` to people who are not logged in. It SHALL ask for an e-mail address, require a well-formed one before sending, and after the API accepts the request SHALL replace the form with a neutral confirmation that does not say whether the address has an account.

#### Scenario: Request a link
- **WHEN** a person enters `tom@example.com` and submits
- **THEN** the app calls `POST /api/auth/forgot-password` with `{"email":"tom@example.com"}` and, after 202, shows that a link was sent if an account exists for that address

#### Scenario: Invalid address
- **WHEN** a person submits an empty or malformed address
- **THEN** the field shows the problem and no request is sent

#### Scenario: Logged in
- **WHEN** a logged-in person opens `/forgot-password`
- **THEN** the app sends them to `/cards`

### Requirement: A person can choose a new password from the link
The web app SHALL serve `/reset-password?token=<token>`, ask for a new password and send it with the token to `POST /api/auth/reset-password`. It SHALL show the result: a changed password with a link to `/login`, or an invalid link with a link to `/forgot-password` and no error notification. A password problem SHALL show at the password field.

#### Scenario: Password changed
- **WHEN** a person opens the link, enters a valid new password and submits, and the API answers 204
- **THEN** the page says the password was changed and links to `/login`

#### Scenario: Weak password
- **WHEN** a person enters `short1`
- **THEN** the field shows the password rule and no request is sent

#### Scenario: Invalid or expired link
- **WHEN** the API answers 400 without field errors
- **THEN** the page says the link is invalid or has expired, links to `/forgot-password` and shows no error notification

#### Scenario: Link without a token
- **WHEN** a person opens `/reset-password` without a token
- **THEN** the page says the link is invalid or has expired and offers no password form
