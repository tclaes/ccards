# Spec Delta

## MODIFIED Requirements

### Requirement: Public endpoints stay public
The authentication endpoints (`register`, `verify-email`, `resend-verification`, `login`, `refresh`, `logout`), Swagger UI and `/api/health` SHALL keep answering requests without an access token. The card API is not public (see `card-ownership`).

#### Scenario: Health without login
- **WHEN** a client without a token calls `/api/health`
- **THEN** the response is 200

#### Scenario: Cards without login
- **WHEN** a client without a token lists cards
- **THEN** the response is 401
