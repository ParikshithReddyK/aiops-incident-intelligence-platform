# Continuous integration and container image delivery

The GitHub Actions workflow in `.github/workflows/ci-cd.yml` validates the
platform from a fresh checkout on GitHub-hosted Ubuntu runners. It runs on
pushes and pull requests targeting main, on version-tag pushes, and when
manually dispatched.

## Quality gates

```mermaid
flowchart TD
    Change["Push / pull request / manual run"] --> Java["Java 21 build + tests"]
    Change --> Python["Python 3.14 ML + simulation tests"]
    Change --> Web["Node 24 typecheck + tests + build"]
    Java --> Integration["Build and verify application images"]
    Python --> Integration
    Web --> Integration
    Integration --> Compose["Full Compose deployment + monitoring"]
    Compose --> Live["Live Java / Python hybrid integration tests"]
    Live --> Tag{"Explicit version-tag push?"}
    Tag -->|No| Complete["CI complete; no image publication"]
    Tag -->|Yes| Archive["Archive tested images"]
    Archive --> Publish["Publish to GHCR"]
```

The three component jobs run independently. The integration job depends on all
of them succeeding. The ordinary Java test job leaves the opt-in live ML tests
disabled; the integration job explicitly enables them via the repository's
live verification script and checks that all expected tests actually ran.

| Job | Checks |
| --- | --- |
| Backend | Gradle clean build, unit and PostgreSQL Testcontainers tests |
| ML and simulation | Pinned numerical dependencies, FastAPI/ML tests, synthetic-data and security-check tests, tracked-repository safeguards |
| Frontend | Lockfile install, TypeScript typecheck, Vitest, production build |
| Integration | Container builds, synthetic model publication, isolated write/read smoke test, full Compose health and monitoring, runtime safeguards, live hybrid tests |
| Publish | Version-tag pushes only; checksum and image label validation, GHCR publication |

## Reproducible model verification

The integration job builds the ML image, then generates a new synthetic
dataset with seed 42 and trains/publishes the 200-tree Isolation Forest inside
that image's Python runtime. The generated files are retained in the disposable
runner checkout and mounted read-only by the smoke test and application
Compose stack. This avoids relying on uncommitted artifacts or moving a
serialized model between unrelated Python/library environments.

The workflow does not upload the generated dataset or model and does not bake
them into the published application images. The trained model must be separately
provisioned from a trusted training process when deploying an ML image. The
synthetic metrics and anomaly examples validate functionality, not production
model performance.

## Isolated deployment verification

The integration job uses its own uniquely named Compose project. It generates
temporary database and Grafana passwords, masks them in workflow logs, and
configures an empty database. It builds the existing three Dockerfiles and
first runs the standalone container smoke script.

It then starts the full Compose stack with monitoring and checks model
availability, health, same-origin API routing, persisted-data retrieval,
Prometheus scraping and Grafana connectivity. It also runs the read-only local security checker against the deployed
containers. Finally, it runs the live hybrid verification script against
the containerized ML service. See [release-validation.md](release-validation.md)
for the scope and limitations of these checks.

The cleanup step removes only the uniquely named disposable Compose project
and its volumes and deletes the temporary environment files. These destructive
cleanup commands are for the ephemeral CI runner only; never run them against
the local development project containing persistent user data.

## View a CI run

1. Push the workflow to main, or open a pull request targeting main.
2. Open the repository's **Actions** tab, select **AIOps CI/CD** and inspect the
   jobs. The backend, ML and frontend jobs must pass for integration to run.
3. Inspect the test output or download the Java/Python test report artifacts
   when available.
4. On a regular branch push, the Publish job is expected to be skipped.

An Actions failure should be investigated rather than bypassed by disabling
tests. Optional model artifacts are created in CI, so developers do not need
to commit local `joblib` files, datasets or credentials.

## Release images (optional; not triggered by an ordinary commit)

Only a push of a version tag such as `v1.0.0` or `v1.0.0-rc.1` can publish.
After quality gates pass, the integration job archives the three tested images
and records a SHA-256 checksum. The release job downloads that specific
workflow-run artifact, verifies its checksum and confirms the images' revision
and source labels before publishing. It does not recompile or rebuild them.

The release job uses the repository's temporary `GITHUB_TOKEN` with
`packages: write`. All other jobs have only `contents: read`. No personal
access token or cloud deployment credentials are required for a normal
repository where GitHub Actions package publication is permitted.

After the project is ready for a release, deliberately run:

```bash
git tag -a v1.0.0 -m "AIOps Incident Intelligence Platform v1.0.0"
git push origin v1.0.0
```

The expected images are:

- `ghcr.io/parikshithreddyk/aiops-incident-intelligence-platform-backend:v1.0.0`
- `ghcr.io/parikshithreddyk/aiops-incident-intelligence-platform-ml-service:v1.0.0`
- `ghcr.io/parikshithreddyk/aiops-incident-intelligence-platform-frontend:v1.0.0`

The workflow computes the lowercase repository namespace and preserves the
explicit version tag. It does not push a mutable latest tag. Registry package
visibility and access permissions can be configured separately in GitHub.
If a publication fails midway, some image tags may already exist. Rerun
the failed release job while its one-day image-transfer artifact is available,
or rerun all jobs to recreate the verified images. Treat release tags as
immutable by convention; GitHub does not enforce that convention automatically.

## Security and scope

- Pull requests run the read-only CI workflow, never a privileged
  pull_request_target workflow.
- The checkout action does not retain Git credentials in the checkout.
- Registry write permissions are isolated in the version-tag-only job.
- The release job does not check out or execute repository code; it loads and
  publishes same-run, checksum-verified Docker images.
- Application Docker build contexts exclude local environment files, model
  artifacts and generated datasets. No production credentials are required.
- The GitHub-hosted Ubuntu runner builds Linux amd64 images. Local Mac builds
  continue to use their native architecture; multi-architecture publication is
  not implemented.
- Official GitHub Actions and base images use version tags, not full commit or
  image-digest pins. A hardened release process should pin reviewed immutable
  versions, scan images, protect release tags and require CI checks on main.
- This is CI plus container delivery to GitHub Container Registry, not automatic
  deployment into a cloud account. The local Docker Compose workflow is
  unchanged.

References:
- https://docs.github.com/en/actions/tutorials/publish-packages/publish-docker-images
- https://docs.github.com/en/packages/working-with-a-github-packages-registry/working-with-the-container-registry
- https://github.com/actions/upload-artifact
- https://github.com/actions/download-artifact
