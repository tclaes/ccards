# Delta for web-authentication

## ADDED Requirements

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
