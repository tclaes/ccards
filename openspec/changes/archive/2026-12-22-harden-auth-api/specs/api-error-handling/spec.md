# Delta for api-error-handling

## MODIFIED Requirements

### Requirement: Failed API requests return RFC 9457 problem details
Every failed request to the API (any 4xx or 5xx produced by the application) SHALL be answered with content type `application/problem+json` and a body containing `title`, `status`, `detail` and `instance`, where `status` equals the HTTP status code of the response. `type` is omitted while no specific problem type is defined, which RFC 9457 defines as `about:blank`.

#### Scenario: Unknown resource path
- **WHEN** a client with a valid access token requests an API path that does not exist
- **THEN** the response is 404 with content type `application/problem+json` and a body whose `status` is 404

#### Scenario: Method not allowed
- **WHEN** a client with a valid access token calls an existing path with an unsupported HTTP method
- **THEN** the response is 405 with content type `application/problem+json`

#### Scenario: Malformed request body
- **WHEN** a client sends a request body that is not valid JSON
- **THEN** the response is 400 with content type `application/problem+json`
