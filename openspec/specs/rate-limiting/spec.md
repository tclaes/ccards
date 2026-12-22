# rate-limiting Specification

## Purpose

Slows down password guessing, mail flooding and probing for registered addresses. It covers which requests to the public authentication endpoints are limited, what they are counted by, and how a client is told to wait.

## Requirements

### Requirement: Public authentication requests are limited per client address
The API SHALL limit how many requests one client IP address can make to the public operations under `/api/auth`, by default 30 per 15 minutes for all of them together. `refresh` and `logout` SHALL have their own limit, by default 120 per minute. Requests of one address SHALL NOT count for another.

#### Scenario: Too many requests from one address
- **WHEN** a client has used up the limit of its address and calls login, register, verify-email, resend-verification, forgot-password or reset-password
- **THEN** the response is 429 and the operation is not carried out

#### Scenario: Another address is unaffected
- **WHEN** one address is over the limit and a client with another address logs in
- **THEN** the login is handled normally

#### Scenario: Renewing a session has its own limit
- **WHEN** an address has used up the limit for the other operations and calls refresh with a valid cookie
- **THEN** the response is 200

#### Scenario: One IPv6 network
- **WHEN** requests come from different addresses in the same IPv6 /64 network
- **THEN** they count for the same limit

#### Scenario: Forged address header
- **WHEN** a client sends a different `X-Forwarded-For` with every request and no proxy is configured
- **THEN** the requests still count for the same limit

### Requirement: Login attempts are limited per e-mail address
The API SHALL limit login attempts for one e-mail address, by default 10 per 15 minutes, whatever client address they come from and whether or not they succeed. Different spellings that log in to the same account SHALL share the limit.

#### Scenario: Guessing from many addresses
- **WHEN** 10 logins for `tom@example.com` were attempted from different client addresses and another one follows
- **THEN** the response is 429, even with the right password

#### Scenario: Other letter case
- **WHEN** the limit for `tom@example.com` is used up and a client logs in as ` TOM@Example.com `
- **THEN** the response is 429

#### Scenario: Another account
- **WHEN** the limit for `tom@example.com` is used up and a client logs in as `ann@example.com`
- **THEN** the login is handled normally

### Requirement: Requested mails are limited per e-mail address
The API SHALL limit how often a verification mail or reset mail can be requested for one e-mail address, by default 5 per hour for both together.

#### Scenario: Flooding a mailbox
- **WHEN** 5 mails were requested for an address within an hour and another request follows
- **THEN** the response is 429 and no mail is sent

### Requirement: Limits do not reveal accounts
The limits per e-mail address SHALL apply in the same way to addresses that are not registered.

#### Scenario: Unknown address
- **WHEN** a client makes more login or mail requests for an unregistered address than the limit allows
- **THEN** the answers, including the 429, are the same as for a registered address

### Requirement: Capacity returns gradually
Used capacity SHALL come back evenly over the period of the limit, and a rejected request SHALL NOT use any.

#### Scenario: Waiting
- **WHEN** a client over the login limit of 10 per 15 minutes waits 90 seconds
- **THEN** one more attempt is accepted

### Requirement: A limited request is told when to retry
A request over a limit SHALL be answered with a 429 problem response and a `Retry-After` header with the number of whole seconds, at least 1, after which a request is accepted. The contract SHALL describe this response for every limited operation.

#### Scenario: Retry-After
- **WHEN** a request is rejected because of a limit
- **THEN** the response is 429 with content type `application/problem+json` and a `Retry-After` of at least 1

#### Scenario: Message in the web app
- **WHEN** a person submits the login form and the API answers 429
- **THEN** the app shows the problem's message and keeps the form filled in

### Requirement: Limits are configurable
The size and period of each limit SHALL be configurable without changing code, and the API SHALL refuse to start when one is missing or not positive.

#### Scenario: Other limit
- **WHEN** the API is started with a login limit of 3 and four logins for one address follow
- **THEN** the fourth is answered with 429
