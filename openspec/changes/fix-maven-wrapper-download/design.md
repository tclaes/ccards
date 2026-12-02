# Design

## Context

`apps/api/.mvn/wrapper/maven-wrapper.properties` uses `distributionType=only-script`: `mvnw` itself downloads the zip named in `distributionUrl` into `~/.m2/wrapper/dists/` on first use. On the Ubuntu runner it picks `wget --quiet` with a single attempt; on failure it dies with `wget: Failed to fetch ...` and the quiet flag hides the cause. `actions/setup-java` with `cache: maven` caches only `~/.m2/repository` (see `src/cache.ts` in setup-java v4), so the distribution is fetched on every run. Four failed first attempts (runs 45271244897, 45485545946, 46768245454, 46777162051) all failed here, on Maven-cache hits and misses alike, about 0.3 s after Nx started. There is no parallel race: `api:test` depends on `api:build` and no other target calls `./mvnw`.

## Goals / Non-Goals

**Goals:**
- Fetch the distribution at most once per run, before the Nx run, with retries.
- Skip the download entirely on a cache hit.

**Non-Goals:**
- No change to `mvnw`, the wrapper properties, Nx targets or parallelism.
- No retry for Maven dependency downloads (`~/.m2/repository`); Maven already retries those and they are cached by `setup-java`.

## Decisions

- **`actions/cache@v4` on `~/.m2/wrapper`, key `maven-wrapper-${{ hashFiles('apps/api/.mvn/wrapper/maven-wrapper.properties') }}`.** Alternative: rely on `setup-java` `cache: maven`. Rejected: it does not include the wrapper directory. The key changes whenever the Maven version changes.
- **Prefetch step `./mvnw -v` in `apps/api`, wrapped in a 3-attempt shell loop with a short pause.** `mvnw -v` installs the distribution and prints the version without building anything, the same idea as `npx openapi-generator-cli version` for the generator JAR. Alternative: download with `curl --retry` ourselves. Rejected: it duplicates the wrapper's URL and layout logic. Setting `MVNW_VERBOSE=true` on the step makes `wget` print the real error, so a future failure is diagnosable.
- Placed after `setup-java` (needs `JAVA_HOME`) and the cache step, before `nx affected`.
- Caches are saved only when the job succeeds, so a partial download is never stored.

## Risks / Trade-offs

- [Maven Central down for longer than the retries] → the run still fails, now with a visible error; a re-run (or a cache hit) recovers.
- [Corrupt distribution restored from cache] → a failed run never saves; delete the cache entry if it happens.
