# Spec Delta

## MODIFIED Requirements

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
