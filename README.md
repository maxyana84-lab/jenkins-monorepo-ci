# Jenkins Monorepo CI

A CI pipeline in Jenkins for a monorepo with three microservices. It finds the services that changed, lints, tests and scans only those services, builds Docker images tagged `ci-<short_sha>` and pushes them to a dev registry. It posts the result to Slack or MS Teams. The pipeline stops at a manual "ready to deploy" gate. Deployment (CD) is out of scope.

## Repository layout

```
.
├── user-service/            Node.js 22 + Express    (ESLint, node:test, npm audit)
├── transaction-service/     Python 3.13 + FastAPI   (flake8, pytest + coverage, bandit)
├── notification-service/    Go 1.24, stdlib only    (golangci-lint, go test, go vet)
├── shared/ci/               CI logic as plain bash, also runnable on a laptop
│   ├── common.sh            helpers: service discovery, language detection
│   ├── detect-changes.sh    git diff  ->  list of changed services
│   ├── deps.sh              install dependencies (the step that gets retried)
│   ├── lint.sh              lint & code quality
│   ├── test.sh              unit tests, JUnit XML, coverage
│   ├── scan.sh              gitleaks (secrets) and SAST per service
│   └── docker-build.sh      docker build with OCI labels
├── vars/                    Jenkins shared library "monorepo-ci"
│   ├── ciConfig.groovy              branches, agent label, credential IDs
│   ├── detectChangedServices.groovy diff base for PR / push, branch eligibility
│   ├── forEachService.groovy        parallel, fail-fast fan-out per service
│   ├── withRetry.groovy             retry with backoff for flaky steps
│   ├── publishServiceReports.groovy JUnit + coverage HTML
│   ├── dockerBuildPush.groovy       registry login, build, push ci-<sha>
│   └── notifyChat.groovy            Slack / Teams webhook
├── Jenkinsfile              declarative pipeline that uses the library
├── jenkins/init.groovy.d/   setup script for the local demo Jenkins
└── docs/                    screenshots and run logs
```

A service is any top-level folder with a `Dockerfile`. The language is detected from `package.json`, `requirements.txt` or `go.mod`. To add a fourth service, create its folder. You don't need to change the Jenkinsfile.

## Pipeline

```mermaid
flowchart LR
    T["push / PR to main or develop<br/>(webhook)"] --> D["Detect Changes<br/>git diff vs last green build<br/>or PR target"]
    D -->|no service changed| N
    D -->|changed services| L

    subgraph L["Lint & Code Quality (parallel, fail-fast)"]
      L1[user-service<br/>ESLint]
      L2[transaction-service<br/>flake8]
      L3[notification-service<br/>golangci-lint]
    end
    L --> U
    subgraph U["Unit Tests (parallel)"]
      U1[node:test] --- U2[pytest] --- U3[go test -race]
    end
    U -->|JUnit + coverage HTML| S
    subgraph S["Security Scans (parallel)"]
      S0[gitleaks: whole repo]
      S1[npm audit] --- S2[bandit] --- S3[go vet]
    end
    S --> B["Docker Build & Push<br/>ci-&lt;short_sha&gt; to dev registry"]
    B --> A{"main only:<br/>Ready to deploy?<br/>(manual input)"}
    A --> N["Notify Slack / Teams<br/>(post always)"]
```

| Stage | What it does | Fails the build when |
|---|---|---|
| Detect Changes | Diffs `HEAD` against the last successful build of the branch (push) or against `origin/<target>` (PR). If `shared/`, `vars/` or `Jenkinsfile` changed, it selects every service. The first build of a branch also selects every service. | a script error |
| Lint & Code Quality | `deps.sh` with retry, then `lint.sh`: ESLint `--max-warnings=0`, flake8, gofmt + golangci-lint | any lint error |
| Unit Tests | `test.sh`: writes `reports/<svc>/junit.xml` and coverage (lcov / Cobertura XML / Go profile + HTML). The `junit` and `publishHTML` steps publish them. | a failing test |
| Security Scans | gitleaks over the git history; `npm audit --audit-level=high`, `bandit -ll`, `go vet` | a leaked secret or a finding |
| Docker Build & Push | multi-stage, non-root images; tag `ci-<short_sha>`; login and push are retried | build or push error |
| Ready to Deploy? | `input` with a 1 h timeout on `main` only. It holds no agent while it waits. | the person clicks Abort, or the timeout runs out |
| Notification | `post { always }` sends status, branch, commit, services and a link | never (a broken chat only logs a warning) |

### Pipeline requirements and where they are met

| Requirement | Implementation |
|---|---|
| Trigger on push/PR to `main`/`develop` | Multibranch Pipeline + GitHub webhook. `detectChangedServices.isEligible()` skips other branches and PRs to other targets. |
| Change detection with git diff | `shared/ci/detect-changes.sh`, with the base chosen in `vars/detectChangedServices.groovy` |
| Modular, shared library | `vars/` is loaded as global library `monorepo-ci` |
| Parallel per microservice | `forEachService` builds a `parallel` map at runtime |
| Retry for flaky stages | `withRetry` (3 attempts, 5 s / 10 s backoff) on dependency install, registry login and push, and webhook. Lint and tests are not retried, so real failures still show. |
| Fail-fast | `parallelsAlwaysFailFast()` + `failFast: true`. Later stages are skipped after a failure. |
| Manual approval | `Ready to Deploy?` stage (`input`), main only |
| No hardcoded secrets | registry login and webhook URL are Jenkins credentials, used through `withCredentials` and masked in logs. gitleaks guards the repo. |

## Using it in a real Jenkins

**Agent requirements** (label `linux-docker`): bash, git, Docker with BuildKit, Node 22, Python 3.11+, Go 1.24, golangci-lint v2, gitleaks v8, curl. Optional: gotestsum (otherwise it runs through `go run`).

**Plugins:** Pipeline, Pipeline: Groovy Libraries, Git / GitHub Branch Source, Credentials Binding, JUnit, HTML Publisher. Blue Ocean is optional, for the graph view.

1. **Credentials** (Manage Jenkins → Credentials):
   - `dev-registry-creds` (Username with password): Docker Hub user + access token. For ECR, use user `AWS` and the output of `aws ecr get-login-password`, or replace the login line with the Amazon ECR plugin.
   - `chat-webhook-url` (Secret text): Slack or Teams incoming webhook URL. Set `chatType: 'teams'` in `vars/ciConfig.groovy` for Teams.
2. **Global variable** `DEV_DOCKER_REGISTRY`, for example `docker.io/myteam` or `123456789012.dkr.ecr.eu-west-1.amazonaws.com`.
3. **Global Pipeline Library** named `monorepo-ci`: Modern SCM pointing at this repository, default version `main`.
4. **Multibranch Pipeline** with a GitHub branch source. Discover branches and PRs, and filter by name `main|develop|PR-.*`. Add a GitHub webhook to `https://<jenkins>/github-webhook/` so every push and PR starts a build.

Run the checks locally without Jenkins:

```bash
shared/ci/detect-changes.sh origin/main     # which services differ from main
shared/ci/lint.sh user-service
shared/ci/test.sh transaction-service       # reports in reports/transaction-service/
shared/ci/scan.sh notification-service
shared/ci/scan.sh --secrets
DOCKER_REGISTRY=localhost:5000 shared/ci/docker-build.sh user-service ci-$(git rev-parse --short HEAD)
```

`EXTRA_CA_FILE` is optional. When set, `docker-build.sh` passes it to the build as a BuildKit secret, so `npm ci` and `pip install` work behind a TLS-inspecting corporate proxy. The CA is never stored in an image layer.

## Demo run: screenshots and logs

The pipeline ran on Jenkins 2.346.3 with a local registry (`registry:2` with htpasswd auth) and a mock Slack webhook. `jenkins/init.groovy.d/00-demo-setup.groovy` sets everything up from environment variables: admin user, credentials, library and multibranch job.

| # | Scenario | Screenshot | Log |
|---|---|---|---|
| 1 | Multibranch job, branches main and develop | [01](docs/screenshots/01-multibranch-job.png) | |
| 2 | Every service in parallel, waiting for manual approval on main | [02](docs/screenshots/02-main-waiting-approval.png) | |
| 3 | develop: all stages green | [03](docs/screenshots/03-develop-all-services-green.png) | [log](docs/logs/jenkins-develop-6-all-services-green.log) |
| 4 | main: approved ("Approved by admin"), build succeeds | [04](docs/screenshots/04-main-approved-success.png) | [log](docs/logs/jenkins-main-5-main-with-approval.log) |
| 5 | Only `transaction-service` changed, so only it runs | [05](docs/screenshots/05-only-transaction-service.png) | [log](docs/logs/jenkins-develop-7-only-transaction-service.log) |
| 6 | ESLint error: fail-fast, later stages skipped, ❌ sent to chat | [06](docs/screenshots/06-lint-failure-fail-fast.png) | [log](docs/logs/jenkins-develop-8-lint-failure.log) |
| 7 | Fix reverts the change, net diff is empty, nothing to check | [07](docs/screenshots/07-no-service-changes.png) | [log](docs/logs/jenkins-develop-9-no-service-changes.log) |
| 8 | JUnit results (21 tests) | [08](docs/screenshots/08-test-results.png) | |
| 9 | Coverage reports | [09](docs/screenshots/09-coverage-transaction-service.png), [10](docs/screenshots/10-coverage-notification-service.png) | |
| 10 | Chat notifications | [11](docs/screenshots/11-slack-notifications.png) | |
| 11 | Branch build history | [12](docs/screenshots/12-branch-history.png) | |
| 12 | Images in the registry | | [registry-images.txt](docs/logs/registry-images.txt) |
| 13 | All CI scripts run locally | | [local-ci-scripts-run.log](docs/logs/local-ci-scripts-run.log) |

### Problems found during the demo runs

1. **Concurrent golangci-lint runs.** The `main` and `develop` builds ran on the same agent at the same time, and the second run failed with `parallel golangci-lint is running` ([log](docs/logs/jenkins-main-1-golangci-lint-parallel-bug.log)). Fix: `--allow-parallel-runners`. The same run showed that fail-fast works: the other lint branches were aborted at once.
2. **Half-finished dependency installs were trusted.** Fail-fast aborted `pip install` in the middle of a build. The next build saw that `.venv` existed, skipped the install, and failed with `flake8: command not found` ([log](docs/logs/jenkins-main-2-interrupted-install-bug.log)). Fix: `common.sh` writes a marker file only after a complete install. The marker name holds a hash of the lock or requirements file, so an interrupted install or changed dependencies trigger a clean reinstall.
3. **`GIT_PREVIOUS_SUCCESSFUL_COMMIT` is wrong in this setup.** The shared library lives in the same repository, so every build holds two git records. The variable was empty or pointed at the library checkout, and every build selected all services. Fix: read the revision of the last green build from the multibranch `SCMRevisionAction` (`previousGreenCommit()` in `vars/detectChangedServices.groovy`).

## Not done, possible next steps

- SonarQube is optional in the task and is not set up. To add it, put a `sonar-project.properties` in each service and add a `withSonarQubeEnv` + `waitForQualityGate` stage after the lint stage.
- The Coverage plugin (`recordCoverage`) would give coverage trend charts. The demo publishes HTML reports because that plugin was not available offline.
- CD: promote the `ci-<sha>` image that passed the approval gate, for example by retagging it as `release-<sha>`, and deploy with Helm or Argo CD.
