# user-persistence Specification

## Purpose
Defines how user accounts are stored: which data a user holds and which rules the database enforces. Registration, verification, login and card ownership build on this storage.

## Requirements

### Requirement: A user is stored with account details
The system SHALL persist a user with a generated UUID `id`, an `email`, a `passwordHash`, a `status`, a set of `roles` and the audit timestamps `createdAt` and `updatedAt`, which are set automatically.

#### Scenario: Save and read back a user
- **WHEN** a user with all fields is saved and then loaded by its id
- **THEN** every field has the saved value, the id is a UUID assigned by the system and both timestamps are set

#### Scenario: Updated timestamp moves on change
- **WHEN** a saved user is changed and saved again
- **THEN** `updatedAt` is later than before and `createdAt` is unchanged

### Requirement: E-mail addresses are unique regardless of case
The database SHALL reject a second user whose `email` equals an existing one when compared case-insensitively.

#### Scenario: Same e-mail twice
- **WHEN** a user is saved with an e-mail that is already stored
- **THEN** the save fails with a constraint violation and only the first user exists

#### Scenario: Different letter case
- **WHEN** a user is inserted directly with SQL using `Tom@Example.com` while `tom@example.com` is stored
- **THEN** the database rejects it

### Requirement: Required fields are enforced by the database
The database SHALL reject a user that has no `email`, `passwordHash` or `status`, and SHALL reject a `status` that is not one of the supported statuses.

#### Scenario: Missing required field
- **WHEN** a user is saved without a `passwordHash`
- **THEN** the save fails with a constraint violation and nothing is stored

#### Scenario: Unknown status
- **WHEN** a row with a `status` outside the supported statuses is inserted directly with SQL
- **THEN** the database rejects it

### Requirement: Supported statuses and roles
The system SHALL support the statuses `PENDING_VERIFICATION` and `ACTIVE` and the roles `USER` and `ADMIN`, stored by name so that adding a value later does not change existing rows. A user MAY hold several roles.

#### Scenario: Each status round-trips
- **WHEN** a user is saved for each supported status
- **THEN** each loads back with the same status

#### Scenario: Several roles
- **WHEN** a user with the roles `USER` and `ADMIN` is saved and loaded
- **THEN** both roles are present

### Requirement: A user can be looked up by e-mail
The system SHALL find a user by e-mail address without regard to letter case.

#### Scenario: Found with different case
- **WHEN** a user stored as `tom@example.com` is looked up with `TOM@example.com`
- **THEN** that user is returned

#### Scenario: Unknown e-mail
- **WHEN** an e-mail is looked up that no user has
- **THEN** no user is returned
