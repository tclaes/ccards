# email-verification-page Specification

## Purpose
The web page that the link in the verification e-mail opens. It confirms the token, tells the person whether their account is now active and lets them ask for a new link when it is not.

## Requirements

### Requirement: The page confirms the token from the link
The web app SHALL serve `/verify-email`. On opening, it SHALL send the `token` query parameter to the verification API once and show that it is busy until the answer arrives.

#### Scenario: Opening the link
- **WHEN** a person opens `/verify-email?token=abc`
- **THEN** the page confirms the token `abc` with the API once and shows a loading state meanwhile

### Requirement: Success is shown
When the API accepts the token, the page SHALL tell the person that their e-mail address is verified and their account is active, and offer a link to the cards overview.

#### Scenario: Valid link
- **WHEN** the API accepts the token
- **THEN** the page says the account is active and links to `/cards`

### Requirement: An unusable link is explained
When the API rejects the token, or the URL has no token, the page SHALL say that the link is invalid or has expired, without a generic error notification, and SHALL offer the form to request a new link.

#### Scenario: Expired or used link
- **WHEN** the API answers 400 for the token
- **THEN** the page says the link is invalid or expired, shows the request form and no error toast appears

#### Scenario: No token
- **WHEN** a person opens `/verify-email` without a token
- **THEN** the page calls no API and shows the invalid-link message with the request form

#### Scenario: Server error
- **WHEN** the verification call fails for another reason, such as a 500 or no network
- **THEN** the page says the e-mail could not be verified right now and offers to try again

### Requirement: A new link can be requested from the page
The request form SHALL take an e-mail address, require it to be filled in and well formed, and send it to the resend API. After a 202 it SHALL show the same neutral confirmation for every address.

#### Scenario: Request a new link
- **WHEN** a person submits `tom@example.com` and the API answers 202
- **THEN** the page says that a new link has been sent if an account is waiting for verification at that address

#### Scenario: Invalid address
- **WHEN** a person submits the form with an empty or malformed address
- **THEN** the field shows a validation message and no request is sent
