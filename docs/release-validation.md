# Release validation and local security review

The application is a local-first, portfolio and demonstration deployment.
The checks below establish a repeatable baseline for release review. They
do not certify that the application is production-ready or free of vulnerabilities.

## 1. Verify the existing system

From the repository root, with Docker Desktop running:

```bash
docker compose -f docker-compose.yml -f docker-compose.app.yml \
  -f docker-compose.monitoring.yml -f docker-compose.app-monitoring.yml \
  up -d --wait --wait-timeout 240

bash scripts/verify-compose-deployment.sh --monitoring
```

This checks the running PostgreSQL, Java, Python and React services, trained
model availability, API gateway, existing data retrieval, Prometheus scraping
and Grafana health. It performs read-only HTTP checks on the development stack.

The preceding local checks on January 1, 2027 confirmed all six containers
healthy and successful Compose verification with the mounted Isolation Forest
model version 1.0. At that observation, the local demonstration database
contained 631 log events and 12 incidents. Those are changing local counts,
not hard-coded test assertions.

## 2. Run the security checklist

Stage the intended source files for the commit under review so the index contains the changes to be released. Then run:

```bash
python3 -m unittest discover -s scripts/tests -p test_release_security.py -v
git diff --cached --check
python3 scripts/verify_local_security.py
```

The checker is read-only. For repository-only use (for example, a fresh
checkout with no Docker daemon):

```bash
python3 scripts/verify_local_security.py --repository-only
```

### Repository checklist

- Reject tracked local environment files, generated dependency directories,
  serialized model artifacts, generated datasets and recognized key file types.
- Verify ignore rules for local credentials, the virtual environment, build
  outputs, generated datasets and trained artifacts, while retaining the
  versioned environment example.
- Check staged text blobs for selected recognizable token and private-key
  signatures. Report only the type, filename and line number, never the match.
- Inspect the Git index instead of opening untracked local secret files.

The checker skips binary files, Git submodule contents and blobs larger than
5 MiB. It reports the number skipped. It does not scan Git history, all token
formats, arbitrary passwords, dependency vulnerabilities, binary artifacts,
container layers or the untracked working tree. A passing result means no
finding was detected by these specific checks. A finding requires review;
false positives are possible. Do not paste suspected secret values into chat
or issue trackers. If a real credential was committed, revoke/rotate it and
review repository history before release.

### Runtime checklist

The checker inspects selected Docker fields, not complete container environments.

| Check | Scope |
| --- | --- |
| Running containers and loopback-only expected port mappings | All six services |
| No privileged mode, host network/PID namespace, host root or runtime socket mount | All six services |
| Non-root runtime UID, no-new-privileges, dropped capabilities and no added capabilities | Java, Python and React containers |
| Read-only model bind mount | Python intelligence service |
| Expected application and monitoring network topology | All six services |

The existing deployment verifier separately checks that the nginx frontend
gateway does not expose the Prometheus actuator endpoint.

The Python security unit tests use temporary Git repositories and synthetic
container inspection fixtures. They do not require Docker or access to
real credentials. The actual runtime checklist must also succeed on the
running local or disposable CI stack.

## 3. Run real hybrid ML integration

Use Java 21 and the model service running at its default local address.
On macOS select Java 21 when needed:

```bash
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
export PATH="$JAVA_HOME/bin:$PATH"
AIOPS_ML_URL=http://127.0.0.1:8000 bash scripts/verify-live-hybrid.sh
```

This executes the existing targeted live Java tests against real Python
inference using isolated Testcontainers databases. It validates that the
expected three tests ran rather than being skipped. It does not write into
the development Compose PostgreSQL database. Do not use the macOS
`java_home` command on Linux; select an installed Java 21 there instead.

## 4. CI and release gate

The CI workflow includes the repository-only security check after the
Python/unit tests. It also runs the complete runtime security check after
starting its disposable monitored stack and before the live hybrid tests.
The normal branch workflow must succeed before creating a release tag.

### Recorded release-candidate evidence

At the January 1, 2027 review of commit `caf64e6`:

| Gate | Observed result |
| --- | --- |
| Local Compose deployment with monitoring | All six services healthy; deployment verifier passed |
| Security unit tests | 13 passed |
| Repository and runtime safeguards | Passed for the inspected Git index and all six containers |
| Live hybrid integration | 3 executed, 0 skipped, 0 failures, 0 errors |
| Initial GitHub Actions run for `20ea8f3` | Successful in 4 minutes 45 seconds, as shown in the Actions dashboard |
| Updated CI run for `caf64e6` | In progress at the time of the screenshot |
| Tagged image publication | Not yet verified |

These are historical local and workflow observations, not a claim that later
revisions or tags have passed. Review the live Actions status for the exact
commit you intend to release.

### Final release checklist

- [ ] Latest main commit has a successful Actions run; all component tests,
  production builds, repository and deployment checks, and live hybrid tests pass.
- [ ] Local monitored deployment and security verification succeed.
- [ ] Final README, architecture, demonstration and known limitations are reviewed.
- [ ] GHCR package publication permissions and target release tag are reviewed.

Only when the checklist passes, follow the explicit version-tag instructions
in [CI/CD](ci-cd.md). Ordinary branch pushes do not publish container images.
Verify the tag-triggered workflow and all three image tags before announcing
a published release. A tag-triggered failure requires investigation, not
disabling a gate.

## Known remaining production gaps

| Area | Limitation / next step |
| --- | --- |
| Access control | Application endpoints are not authenticated or authorized. Keep the stack local; introduce authentication and role-based authorization before exposing it. |
| Transport | Local HTTP is intentional; use TLS and secure reverse proxy configuration before remote access. |
| Secrets | Local ignored environment files and CI-generated credentials are sufficient for this demo; use managed secrets and rotation in production. |
| Supply chain | No comprehensive image or dependency CVE scan is performed. Add a reviewed dependency/image scanning policy and immutable pins before production. |
| Data protection | Backups, restore drills, retention, redaction and tenant isolation are not implemented. Do not ingest sensitive production logs. |
| Availability | This is a single-host demonstration, not a fault-tolerant clustered service. |
| ML assurance | The model was trained/evaluated on synthetic data. Validate representative real workloads, drift and alert quality before operational reliance. |
| Security assurance | The selected automated checks are not an independent audit or a penetration test. |

The project can be released as a validated local demonstration once the
quality gates pass. These limitations must remain visible in public-facing
documentation.
