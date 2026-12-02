# Tasks

## 1. CI workflow

- [x] 1.1 In `.github/workflows/ci.yml`, add an `actions/cache@v4` step for `~/.m2/wrapper`, keyed on `hashFiles('apps/api/.mvn/wrapper/maven-wrapper.properties')`; verify the YAML parses (`python3 -c "import yaml; yaml.safe_load(open('.github/workflows/ci.yml'))"`)
- [x] 1.2 Add a step before `nx affected` that runs `./mvnw -v` in `apps/api` up to 3 times with `MVNW_VERBOSE=true`; verify locally that the loop succeeds and prints the Maven version, and that it fails after 3 attempts when the download cannot succeed
- [ ] 1.3 Verify on the PR: the first run shows a wrapper cache miss and one download in the prefetch step, a re-run shows a cache hit, and `api:build` logs no download

## 2. Documentation

- [x] 2.1 Describe the Maven prefetch and wrapper cache in the README section "Continuous integration"; verify the text matches `ci.yml`

## Workflow follow-up

- Archive this change inside the PR before merging.
- Over the next PR runs, confirm the wrapper download error does not recur (issue #75 acceptance criterion).
