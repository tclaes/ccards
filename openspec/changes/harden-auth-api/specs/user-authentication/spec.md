# Delta for user-authentication

## MODIFIED Requirements

### Requirement: An active user can log in
The API SHALL accept `POST /api/auth/login` with an `email` (any letter case, surrounding spaces ignored) and a `password`, without authentication. For an `ACTIVE` user with the right password it SHALL respond 200 with an `accessToken`, `tokenType` `Bearer`, `expiresIn` in seconds and the `userId` the token belongs to, and set the refresh-token cookie.

#### Scenario: Successful login
- **WHEN** an active user logs in with their e-mail and password
- **THEN** the response is 200 with an access token, `tokenType` `Bearer`, `expiresIn` 900 and the user's `userId`, and a refresh-token cookie is set

#### Scenario: E-mail in another letter case
- **WHEN** `tom@example.com` is active and logs in as ` TOM@Example.com `
- **THEN** the login succeeds

### Requirement: A refresh token can be exchanged once for new tokens
The API SHALL accept `POST /api/auth/refresh` with the refresh-token cookie. For a valid, unexpired, unused token of an `ACTIVE` user it SHALL respond 200 with a new access token and the `userId` it belongs to, set a new refresh-token cookie and make the presented token used. A missing, unknown, expired or revoked token, or a user that is no longer `ACTIVE`, SHALL give 401 and clear the cookie.

#### Scenario: Refresh
- **WHEN** a client calls refresh with the cookie from its login
- **THEN** the response is 200 with a new access token and a different refresh-token cookie

#### Scenario: No cookie
- **WHEN** a client calls refresh without a cookie
- **THEN** the response is 401 as a problem response

#### Scenario: Expired refresh token
- **WHEN** a client calls refresh with a refresh token issued more than 7 days ago
- **THEN** the response is 401 and the cookie is cleared

### Requirement: Public endpoints stay public
The authentication endpoints (`register`, `verify-email`, `resend-verification`, `forgot-password`, `reset-password`, `login`, `refresh`, `logout`), Swagger UI and `/api/health` SHALL keep answering requests without an access token. Nothing else is public (see `api-security-hardening`).

#### Scenario: Health without login
- **WHEN** a client without a token calls `/api/health`
- **THEN** the response is 200

#### Scenario: Cards without login
- **WHEN** a client without a token lists cards
- **THEN** the response is 401

### Requirement: Login is part of the API contract
The OpenAPI contract SHALL describe the four operations, their request and response bodies, the refresh-token cookie and a bearer security scheme that `GET /api/auth/me` requires and login, refresh and logout do not, so the generated backend interfaces and web client expose them.

#### Scenario: Contract describes login
- **WHEN** a developer opens the contract
- **THEN** login, refresh, logout and me are defined with their responses, and me requires the bearer scheme
