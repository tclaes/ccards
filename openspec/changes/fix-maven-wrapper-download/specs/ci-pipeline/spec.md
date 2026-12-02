## ADDED Requirements

### Requirement: Maven distribution is fetched once per run
The pipeline SHALL install the Maven distribution used by the Maven Wrapper in a single step that completes before any lint, test or build task starts. That step SHALL retry a failed download a few times before failing the run, and SHALL reuse a cached distribution when the wrapper configuration is unchanged.

#### Scenario: Cold runner
- **WHEN** a run starts with no cached Maven distribution
- **THEN** the distribution is downloaded once, before the affected tasks start, and no task downloads it again

#### Scenario: Warm cache
- **WHEN** a run starts and the cache holds the distribution for the current wrapper configuration
- **THEN** no download of the Maven distribution takes place

#### Scenario: Transient download failure
- **WHEN** the first download attempt fails because of a temporary network or server error
- **THEN** the step retries, and the run continues once an attempt succeeds

#### Scenario: Maven version changes
- **WHEN** a pull request changes the distribution in the wrapper configuration
- **THEN** the cache is missed and the new distribution is downloaded once before the affected tasks start
