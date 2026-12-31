# api-security-hardening Specification

## Purpose

Keeps the API closed unless something is deliberately opened. It covers which paths need an access token, how the contract and the API stay in agreement about that, the security headers on every response and the rules for other origins.

## Requirements

### Requirement: Every path needs an access token unless it is listed as public
The API SHALL answer 401 to a request without a valid access token for any path that is not explicitly public, including paths that do not exist.

#### Scenario: New endpoint
- **WHEN** an endpoint is added without any security setting and called without a token
- **THEN** the response is 401

#### Scenario: Unknown path
- **WHEN** a client without a token requests a path that does not exist
- **THEN** the response is 401 as a problem response

### Requirement: The contract states the security of every operation
The OpenAPI contract SHALL require the bearer scheme by default, and public operations SHALL opt out explicitly. The API SHALL accept requests without a token for exactly the operations that opt out.

#### Scenario: Contract and API agree
- **WHEN** every operation of the contract is called without a token
- **THEN** the operations that opt out are not refused for lack of a token, and all others answer 401

### Requirement: Responses carry security headers
Every API response SHALL carry a `Content-Security-Policy` that allows only the API's own resources and no framing, `Referrer-Policy: no-referrer`, `X-Content-Type-Options: nosniff` and `X-Frame-Options: DENY`, and over HTTPS `Strict-Transport-Security`.

#### Scenario: Headers on a response
- **WHEN** a client calls `/api/health`
- **THEN** the response carries these headers

#### Scenario: Swagger UI still works
- **WHEN** a developer opens Swagger UI in a browser
- **THEN** the contract is rendered and the policy blocks nothing it needs

### Requirement: Other origins have no access
The API SHALL NOT send CORS headers that allow another origin. How the refresh-token cookie is protected against cross-site request forgery SHALL be documented.

#### Scenario: Request from another origin
- **WHEN** a request or preflight request carries an `Origin` other than the API's own
- **THEN** the response has no `Access-Control-Allow-Origin` header
