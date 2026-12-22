# user-authentication Specification

## Purpose
Lets an active user prove who they are to the API. It covers logging in, the short-lived access token and long-lived refresh token, renewing and ending a login session, and how requests without a valid token are answered.

## Requirements

### Requirement: An active user can log in
The API SHALL accept `POST /api/auth/login` with an `email` (any letter case, surrounding spaces ignored) and a `password`, without authentication. For an `ACTIVE` user with the right password it SHALL respond 200 with an `accessToken`, `tokenType` `Bearer`, `expiresIn` in seconds and the `userId` the token belongs to, and set the refresh-token cookie.

#### Scenario: Successful login
- **WHEN** an active user logs in with their e-mail and password
- **THEN** the response is 200 with an access token, `tokenType` `Bearer`, `expiresIn` 900 and the user's `userId`, and a refresh-token cookie is set

#### Scenario: E-mail in another letter case
- **WHEN** `tom@example.com` is active and logs in as ` TOM@Example.com `
- **THEN** the login succeeds

### Requirement: Failed logins reveal nothing
The API SHALL answer an unknown e-mail, a wrong password and an account that is not `ACTIVE` with the same 401 problem response and no cookie. A missing `email` or `password` SHALL give 400 with `errors` naming the field.

#### Scenario: Wrong password
- **WHEN** an active user logs in with a wrong password
- **THEN** the response is 401 as a problem response and no cookie is set

#### Scenario: Unknown e-mail and unverified account
- **WHEN** someone logs in with an unregistered e-mail, or a `PENDING_VERIFICATION` user logs in with the right password
- **THEN** each response is the same 401 as for a wrong password

#### Scenario: Missing fields
- **WHEN** a client logs in with an empty body
- **THEN** the response is 400 and `errors` names `email` and `password`

### Requirement: The access token is a short-lived signed JWT
The access token SHALL be a JWT signed with RS256 by the application's own key, valid for 15 minutes, whose subject is the user's `id` and which carries the user's roles. It SHALL be the only credential the API accepts for authenticated requests, sent as `Authorization: Bearer <token>`.

#### Scenario: Token content
- **WHEN** a user logs in
- **THEN** the access token's header names `RS256`, its `sub` is the user's id, it carries role `USER` and it expires 15 minutes after it was issued

#### Scenario: Tampered or foreign token
- **WHEN** a request carries a token whose signature does not match the application's key
- **THEN** the response is 401

#### Scenario: Expired token
- **WHEN** a request carries an access token more than 15 minutes old
- **THEN** the response is 401

### Requirement: The refresh token is an HttpOnly cookie
The refresh token SHALL be a random value of at least 256 bits, valid for 7 days, stored by the system only as a one-way hash, and sent to the client only as a cookie that is `HttpOnly`, `SameSite=Strict`, limited to the path `/api/auth` and `Secure` unless configured otherwise for local development. It SHALL never appear in a response body.

#### Scenario: Cookie attributes
- **WHEN** a user logs in
- **THEN** the `Set-Cookie` header holds the refresh token with `HttpOnly`, `SameSite=Strict`, `Path=/api/auth` and a max age of 7 days

#### Scenario: Only a hash is stored
- **WHEN** a refresh token is issued
- **THEN** the stored value differs from the cookie value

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

### Requirement: Reusing a refresh token ends the login session
When a refresh token that was already exchanged is presented again, the API SHALL respond 401, clear the cookie and revoke every refresh token of the same login session, so the newest one stops working too. Other login sessions of the same user SHALL keep working.

#### Scenario: Stolen token is replayed
- **WHEN** a refresh token is exchanged and then the old token is presented again
- **THEN** the response is 401 and the newest refresh token of that session is rejected as well

#### Scenario: Other sessions are untouched
- **WHEN** a user is logged in on two devices and one session is revoked by reuse
- **THEN** the other device can still refresh

### Requirement: Logging out ends the login session
The API SHALL accept `POST /api/auth/logout`, with or without the refresh-token cookie, and respond 204 after revoking every refresh token of the cookie's login session and clearing the cookie.

#### Scenario: Logout
- **WHEN** a logged-in client logs out and then calls refresh with the same cookie
- **THEN** logout answers 204 with an expired cookie and the refresh answers 401

#### Scenario: Logout without a session
- **WHEN** a client without a cookie logs out
- **THEN** the response is 204

### Requirement: The current user can be read with an access token
The API SHALL serve `GET /api/auth/me` only to requests with a valid access token, answering 200 with the user's `id` and `email`.

#### Scenario: Authenticated
- **WHEN** a client calls `/api/auth/me` with the access token from its login
- **THEN** the response is 200 with that user's `id` and `email`

#### Scenario: Not authenticated
- **WHEN** a client calls `/api/auth/me` without a token
- **THEN** the response is 401 as a problem response with a `WWW-Authenticate: Bearer` header

### Requirement: The API keeps no server-side login state
The API SHALL NOT create HTTP sessions or session cookies; every authenticated request SHALL be authenticated by its own access token.

#### Scenario: No session cookie
- **WHEN** a user logs in and calls `/api/auth/me`
- **THEN** no response sets a `JSESSIONID` cookie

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
