# Proposal

## Why

CI regularly fails in `api:build` with `wget: Failed to fetch .../apache-maven-3.10.1-bin.zip` and passes on a plain re-run (issue #75). The Maven Wrapper downloads the Maven distribution from Maven Central on every run, in a single attempt with no retry, because nothing caches `~/.m2/wrapper`. Any transient network hiccup turns the required `CI` check red.

## What Changes

- Cache the Maven Wrapper distribution (`~/.m2/wrapper`) between runs, keyed on `apps/api/.mvn/wrapper/maven-wrapper.properties`.
- Add a CI step before the `nx affected` run that installs the distribution once (`./mvnw -v` in `apps/api`), retrying a few times on failure; a no-op on a cache hit.
- Document the step in the README section "Continuous integration".

## Capabilities

### New Capabilities

### Modified Capabilities
- `ci-pipeline`: adds a requirement that the Maven distribution is fetched once per run, before the affected tasks, with retries, and reused from cache when the wrapper configuration is unchanged.

## Impact

- `.github/workflows/ci.yml` (the single `CI` job; name and branch protection unchanged) and `README.md`.
- No application code, no Nx project config, no wrapper or dependency changes.
