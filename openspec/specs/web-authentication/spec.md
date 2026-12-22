# web-authentication Specification

## Purpose
Lets a person register, log in and stay logged in from the web app, and keeps the cards behind a login. It covers the pages, the session held in the browser, how API calls carry and renew the access token, and logging out.

## Requirements

### Requirement: A person can log in
The web app SHALL serve `/login` with an e-mail and a password field. Both SHALL be required before anything is sent. On success the person SHALL be taken to the page they were trying to reach, or to `/cards` when there was none.

#### Scenario: Successful login
- **WHEN** a person submits a correct e-mail and password on `/login`
- **THEN** the app is logged in and navigates to `/cards`

#### Scenario: Return to the requested page
- **WHEN** a logged-out person opens `/cards/new`, is sent to `/login` and logs in
- **THEN** the app navigates to `/cards/new`

#### Scenario: Empty fields
- **WHEN** a person submits the form with an empty e-mail or password
- **THEN** no request is sent and the field errors are shown

### Requirement: A failed login is explained without detail
When the API answers a login with 401, the page SHALL say that the e-mail or password is incorrect, or that the account may not be verified yet, and link to the page where a new verification link can be requested. It SHALL NOT show the generic error notification, and it SHALL NOT say which of the two was wrong.

#### Scenario: Wrong credentials
- **WHEN** the API answers the login with 401
- **THEN** the page shows one message about incorrect credentials or an unverified account, with a link to request a new verification e-mail, and no error toast appears

#### Scenario: Server error
- **WHEN** the login call fails with a 500 or no network
- **THEN** the generic error notification appears and the form stays filled in so the person can try again

### Requirement: A person can register
The web app SHALL serve `/register` with an e-mail and a password field, checking before sending that the e-mail is well formed and the password has at least 12 characters, a letter and a digit. Password fields SHALL hide what is typed.

#### Scenario: Successful registration
- **WHEN** a person submits a valid e-mail and password and the API answers 201
- **THEN** the page tells them to check their inbox for the verification link and offers a link to `/login`

#### Scenario: Invalid input
- **WHEN** the e-mail is malformed or the password is too weak
- **THEN** no request is sent and the field errors are shown

#### Scenario: E-mail already registered
- **WHEN** the API answers 409
- **THEN** the page says an account with this e-mail already exists and links to `/login`, without an error toast

#### Scenario: Server-side field errors
- **WHEN** the API answers 400 with field errors
- **THEN** each message is shown at its field

### Requirement: The session survives a reload
The access token SHALL be kept only in memory. When the app starts, it SHALL try to exchange the refresh-token cookie for a new access token and, on success, be logged in before the first page renders. When there is no valid cookie, the app SHALL start logged out without any error notification.

#### Scenario: Reload while logged in
- **WHEN** a logged-in person reloads the page and the refresh cookie is still valid
- **THEN** they are logged in again and stay on the page they were on

#### Scenario: No session
- **WHEN** the app starts and the refresh call answers 401
- **THEN** the app starts logged out and no error toast appears

#### Scenario: Token is not persisted
- **WHEN** the person logs in
- **THEN** the access token is not written to `localStorage`, `sessionStorage` or a cookie readable by scripts

### Requirement: API calls carry the access token
While logged in, the app SHALL send `Authorization: Bearer <accessToken>` on every request to `/api/`, except the calls under `/api/auth/`, which concern the login session itself.

#### Scenario: Token on a card call
- **WHEN** a logged-in person's app requests `/api/cards`
- **THEN** the request carries the bearer header

#### Scenario: No token on public calls
- **WHEN** the app calls `/api/auth/login`
- **THEN** the request carries no bearer header

### Requirement: An expired access token is renewed transparently
When an API call answers 401 while a session exists, the app SHALL refresh the tokens once and repeat the call with the new access token. Calls failing at the same time SHALL share one refresh. When the refresh fails, the app SHALL end the session and navigate to `/login`, remembering the page to return to.

#### Scenario: Expired token
- **WHEN** a call answers 401 and the refresh succeeds
- **THEN** the call is repeated with the new token and the caller receives its result without noticing the renewal

#### Scenario: Parallel calls
- **WHEN** three calls answer 401 at the same time
- **THEN** one refresh request is sent and all three are repeated

#### Scenario: Refresh fails
- **WHEN** a call answers 401 and the refresh also answers 401
- **THEN** the session ends, the app navigates to `/login`, and the refresh itself raises no notification

#### Scenario: No endless retry
- **WHEN** the repeated call answers 401 again
- **THEN** that error is passed to the caller and no second refresh is made

### Requirement: Cards are behind a login
The routes under `/cards` SHALL require a logged-in user; a logged-out visit SHALL be redirected to `/login` with the requested URL remembered. `/login` and `/register` SHALL redirect a logged-in user to `/cards`. `/verify-email` SHALL be reachable by anyone.

#### Scenario: Logged out opens the cards
- **WHEN** a logged-out person opens `/cards`
- **THEN** they are redirected to `/login`

#### Scenario: Logged in opens the login page
- **WHEN** a logged-in person opens `/login`
- **THEN** they are redirected to `/cards`

#### Scenario: Verification link while logged out
- **WHEN** a logged-out person opens `/verify-email?token=abc`
- **THEN** the verification page is shown

### Requirement: A person can log out
The cards overview SHALL offer a log-out control. Using it SHALL end the session on the API, clear the access token from memory and navigate to `/login`. The app SHALL end the local session even when the API call fails.

#### Scenario: Log out
- **WHEN** a logged-in person chooses to log out
- **THEN** the logout call is made, the app is logged out and navigates to `/login`

#### Scenario: Logout call fails
- **WHEN** the logout call fails
- **THEN** the app is still logged out locally and navigates to `/login`
- **AND** when the logged-out marker could be stored, the app is still logged out after a page reload: the unrevoked refresh cookie is not used to log in again until the person logs in again (see the next scenario for when it cannot be stored)
- **AND** the person is told that the server could not end the session

#### Scenario: Logout call fails and web storage is unavailable
- **WHEN** the logout call fails and the browser cannot store the logged-out marker
- **THEN** the app is still logged out locally and the person is warned that this browser cannot remember it
- **AND** a page reload can log the person in again from the unrevoked refresh cookie; this is accepted, because only the server can revoke an HttpOnly cookie
- **AND** if web storage cannot be read, the app does not use the refresh cookie on start

### Requirement: A tab never continues as another account
When a renewal returns tokens of another account than the one the tab is logged in as (someone logged in as that account in another tab), the app SHALL end the session in this tab, tell the person why and navigate to `/login`. It SHALL NOT send any call that was made for the first account with the token of the other.

#### Scenario: Other account in another tab
- **WHEN** a tab is logged in as Tom, another tab logs in as Ann, and a call from Tom's tab answers 401
- **THEN** the call is not repeated, Tom's tab is logged out with a message that another account logged in, and it shows `/login`

#### Scenario: Several calls at once
- **WHEN** a second call from Tom's tab answers 401 after the switch was noticed
- **THEN** it fails without another refresh, and the tab stays logged out

#### Scenario: Ann's tab
- **WHEN** Tom's tab has noticed the switch and a call from Ann's tab answers 401
- **THEN** Ann's session is renewed as usual

#### Scenario: Same account in two tabs
- **WHEN** both tabs are logged in as Tom and a token is renewed
- **THEN** the call is repeated and the person notices nothing
