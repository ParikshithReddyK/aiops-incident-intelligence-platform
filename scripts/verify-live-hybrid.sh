#!/usr/bin/env bash

set -euo pipefail

ROOT_DIR="$(
    cd "$(dirname "${BASH_SOURCE[0]}")/.." &&
    pwd
)"

BACKEND_DIR="$ROOT_DIR/backend"

ML_URL="${AIOPS_ML_URL:-http://127.0.0.1:8000}"

ML_URL="${ML_URL%/}"

PYTHON_BIN="${PYTHON_BIN:-python3}"

echo "========================================"
echo "AIOps live hybrid pipeline verification"
echo "========================================"

command -v docker >/dev/null
command -v curl >/dev/null
command -v "$PYTHON_BIN" >/dev/null

echo
echo "[1/5] Verifying Docker"

docker info --format '{{.ServerVersion}}'

echo
echo "[2/5] Verifying Python intelligence service"

curl \
    --fail \
    --silent \
    --show-error \
    --connect-timeout 5 \
    --max-time 15 \
    "$ML_URL/health" |
    "$PYTHON_BIN" -c '
import json
import sys

health = json.load(sys.stdin)

if health.get("status") != "UP":
    raise SystemExit("ML service is not healthy")

print(json.dumps(health, indent=2))
'

echo
echo "[3/5] Verifying trained model"

curl \
    --fail \
    --silent \
    --show-error \
    --connect-timeout 5 \
    --max-time 30 \
    "$ML_URL/api/v1/ml/model" |
    "$PYTHON_BIN" -c '
import json
import sys

model = json.load(sys.stdin)

if model.get("algorithm") != "IsolationForest":
    raise SystemExit("Expected IsolationForest model")

if not model.get("modelVersion"):
    raise SystemExit("Missing model version")

if model.get("threshold") is None:
    raise SystemExit("Missing model threshold")

expected_features = [
    "error_rate",
    "warning_rate",
    "logs_per_minute",
    "unique_template_ratio",
]

if model.get("featureNames") != expected_features:
    raise SystemExit("Incompatible model feature contract")

print("Algorithm:", model["algorithm"])
print("Model version:", model["modelVersion"])
print("Threshold:", model["threshold"])
print("Feature contract:", model["featureNames"])
'

echo
echo "[4/5] Executing live integration tests"

cd "$BACKEND_DIR"

export AIOPS_ML_LIVE_TEST=true
export AIOPS_ML_URL="$ML_URL"

# The original live test exercises statistical detection.
# The new hybrid integration class explicitly overrides this.
export AIOPS_ML_HYBRID_MODE=STATISTICAL_ONLY

export AIOPS_ML_ANALYSIS_WINDOW_MINUTES=5
export AIOPS_ML_ANALYSIS_BASELINE_WINDOWS=5

./gradlew test \
    --rerun-tasks \
    --tests "com.aiops.incidentplatform.ml.integration.MlLivePipelineIntegrationTest" \
    --tests "com.aiops.incidentplatform.ml.integration.MlLiveHybridPipelineIntegrationTest"

echo
echo "[5/5] Validating JUnit execution results"

"$PYTHON_BIN" - "$BACKEND_DIR/build/test-results/test" <<'PYTHON'
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

directory = Path(sys.argv[1])

expected = {
    "com.aiops.incidentplatform.ml.integration.MlLivePipelineIntegrationTest": 1,
    "com.aiops.incidentplatform.ml.integration.MlLiveHybridPipelineIntegrationTest": 2,
}

total = 0

for suite_name, expected_tests in expected.items():

    report = directory / f"TEST-{suite_name}.xml"

    if not report.is_file():
        raise SystemExit(f"Missing test report: {report}")

    suite = ET.parse(report).getroot()

    tests = int(suite.attrib.get("tests", 0))
    skipped = int(suite.attrib.get("skipped", 0))
    failures = int(suite.attrib.get("failures", 0))
    errors = int(suite.attrib.get("errors", 0))

    print(
        f"{suite_name.rsplit('.', 1)[-1]}: "
        f"tests={tests}, skipped={skipped}, "
        f"failures={failures}, errors={errors}"
    )

    if tests != expected_tests:
        raise SystemExit(
            f"Expected {expected_tests} tests, found {tests}"
        )

    if skipped or failures or errors:
        raise SystemExit(
            f"Live verification did not pass: {suite_name}"
        )

    total += tests

print()
print(f"SUCCESS: All {total} live integration tests passed.")
PYTHON

echo
echo "Live hybrid pipeline verification complete."
