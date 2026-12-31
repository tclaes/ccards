# Delta for api-service

## MODIFIED Requirements

### Requirement: Only the health management endpoint is exposed
The service SHALL expose no management or monitoring endpoints over HTTP other than the health endpoint.

#### Scenario: Other management endpoints are not reachable
- **WHEN** a client requests a management path other than health on a running service (for example `/api/env`, `/api/beans` or `/actuator/env`)
- **THEN** the response has status 401 without an access token and 404 with one, and contains no configuration or environment data
