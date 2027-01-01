# End-to-end demonstration

This walkthrough connects synthetic telemetry, PostgreSQL persistence, real model inference, incident evidence, root-cause ranking and the React dashboard. Use only a dedicated local demonstration environment and synthetic data. The example adds records to the configured PostgreSQL database.

## 1. Before starting

Complete the [README quick start](../README.md#quick-start-local-full-stack-deployment). From the repository root, verify Docker, model availability, backend, frontend and monitoring:

```bash
bash scripts/verify-compose-deployment.sh --monitoring
curl -fsS http://127.0.0.1:8000/api/v1/ml/model | python3 -m json.tool
```

For the one-off replay, use Java 21 on the host with the repository's Gradle wrapper and Python 3 for the demonstration scripts. On macOS:

```bash
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
export PATH="$JAVA_HOME/bin:$PATH"
```

On other operating systems, select your installed Java 21 using the appropriate platform-specific configuration.

Keep automatic frequency and ML scheduling disabled for the controlled scenario to prevent the background jobs from racing the replay. The README's Compose start commands set those environment flags. Check the existing stack configuration if it was started differently.

## 2. Generate and ingest synthetic events

Run the following commands from the repository root:

```bash
DEMO_FILE="$(mktemp /tmp/aiops-demo.XXXXXX)"
python3 scripts/demo_log_generator.py --seed 42 > "$DEMO_FILE"

# Dry run: validate the data without making network requests.
python3 scripts/demo_log_ingestion.py "$DEMO_FILE"

# Apply: write the validated synthetic logs and verify persisted counts.
python3 scripts/demo_log_ingestion.py "$DEMO_FILE" --apply
```

Keep the generated file for the remaining steps. The generator produces a synthetic service namespace and time-aligned events; the namespace and timestamps may differ between runs. The ingestion tool checks for an existing demo namespace and avoids blindly duplicating it. If it reports existing or partially ingested data, review [the ingestion guide](demo-log-ingestion.md) before proceeding. Do not bypass duplicate protections.

The seed-42 run recorded on December 29 contained 597 events across order and payment services, including 68 payment-service errors (65 in the selected anomalous window).

## 3. Select the anomalous window

```bash
python3 scripts/verify_demo_ml.py "$DEMO_FILE" --target
DEMO_SERVICE="$(python3 scripts/verify_demo_ml.py "$DEMO_FILE" --service)"
DEMO_END="$(python3 scripts/verify_demo_ml.py "$DEMO_FILE" --window-end)"

printf 'Service: %s\nWindow end: %s\n' "$DEMO_SERVICE" "$DEMO_END"
```

The target selection identifies the high-error payment-service window in the generated fixture. Its recorded profile was 80 total logs, 65 errors and 10 warnings. Use the script's actual output instead of hard-coding an old service name or time.

## 4. Replay hybrid detection

Use the dedicated `demo-replay` Spring profile. The following command starts a separate, non-web Java process, shares the local Compose PostgreSQL database and calls the ML service exposed on loopback. It does not start another HTTP server on port 8080.

From the root of the local checkout, after selecting the variables in Step 3:

```bash
(
  set -a
  . ./.env
  set +a
  export AIOPS_ML_URL=http://127.0.0.1:8000

  cd backend
  ./gradlew bootRun --args="--spring.profiles.active=demo-replay --spring.main.web-application-type=none --aiops.detection.scheduling-enabled=false --aiops.ml.analysis.scheduling-enabled=false --aiops.ml.analysis.window-minutes=5 --aiops.ml.analysis.baseline-windows=5 --aiops.ml.hybrid.mode=HYBRID --aiops.demo.service=$DEMO_SERVICE --aiops.demo.window-end=$DEMO_END"
)
```

Only source a trusted local `.env` using shell-compatible values. The default local database host/port and the ML URL must point to the same running Compose environment used for ingestion. Do not run the replay against a production database.

Inspect the `DEMO_REPLAY_RESULT` line and the detector assessment. The previously verified model returned `ANOMALOUS` from both detectors and created a new incident with trigger `BOTH`. The runner is scoped to the selected service and window; repeated evaluation of the same incident identity is protected against duplicate creation. An unexpected result should be investigated rather than forced by modifying the threshold or test expectations.

For implementation and replay-specific options, see [controlled ML replay](demo-ml-replay.md).

## 5. Verify persisted evidence and investigate

```bash
python3 scripts/verify_demo_ml.py "$DEMO_FILE"
```

The verifier queries the running backend and reports incident details, model evidence, statistical status, root-cause candidates and links that contain the incident ID. On success it prints real hybrid evidence and RCA verification.

Use the generated incident, anomaly and RCA URLs. Do not rely on a fixed UUID from a previous run.

Suggested demonstration order:

1. **Operations overview** — show live totals, log activity and incident distribution.
2. **Log explorer** — filter to the generated payment-service namespace and ERROR events; inspect the event window.
3. **Incidents** — open the detected anomaly incident and explain its severity, detector trigger and detection window.
4. **Anomaly evidence** — compare the statistical baseline with model inference, including score, threshold and version.
5. **Root-cause view** — review the ranked evidence and supporting messages. Explain that the candidate is a hypothesis.
6. **Lifecycle history** — optionally acknowledge and resolve a dedicated synthetic incident through the UI, and inspect its persisted audit history. These operations intentionally change the demonstration's incident state.
7. **Observability** — open Prometheus targets and the provisioned Grafana dashboard. Explain that metrics characterize the running stack, not model correctness by themselves.

Local URLs: application http://127.0.0.1:5173, Prometheus http://127.0.0.1:9090/targets, Grafana http://127.0.0.1:3000/d/aiops-operations/.

## 6. Recorded reference result

The December 29, 2026 local seed-42 demonstration returned:

| Evidence | Observed result |
| --- | --- |
| Ingestion | 597 persisted events |
| Target event count | 80 |
| Detector trigger | BOTH |
| Statistical / model status | ANOMALOUS / ANOMALOUS |
| Model version | 1.0 |
| Score / threshold | 0.6928748584 / 0.5475516268 |
| RCA status | CANDIDATES_FOUND |
| Ranked candidate | DATABASE_CONNECTIVITY |
| Candidate ranking score | 100 |

These are historical observed results on synthetic fixtures, not guaranteed outputs for arbitrary workloads. Root-cause score 100 is not a probability of correctness. Model metrics and the separate held-out evaluation are described in the [README](../README.md#machine-learning-evaluation).

## 7. Verification and shutdown

From the repository root:

```bash
bash scripts/verify-compose-deployment.sh --monitoring
python3 scripts/verify_local_security.py
AIOPS_ML_URL=http://127.0.0.1:8000 bash scripts/verify-live-hybrid.sh
```

The live test script uses isolated Testcontainers databases and verifies that all three expected tests actually execute, independently of the demo data. When finished, stop the Compose services without deleting their volumes. Remove your temporary synthetic event file only when you no longer need to replay or verify it.

For a fresh automated integration path, see [CI/CD](ci-cd.md). For known gaps and release gates, see [release validation](release-validation.md).
