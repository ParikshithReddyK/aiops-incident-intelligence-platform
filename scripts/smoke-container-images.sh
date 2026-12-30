#!/usr/bin/env bash
# Start a disposable, isolated stack to verify the three application images.
# It never joins the development Compose network or uses its PostgreSQL volume.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MODEL_DIR="$ROOT/ml-service/models/isolation_forest"
PREFIX="aiops-image-smoke-$(date +%s)-$$"
NETWORK="$PREFIX-net"
DB="$PREFIX-db"
ML="$PREFIX-ml"
BACKEND="$PREFIX-backend"
FRONTEND="$PREFIX-frontend"

for command in docker python3; do
    command -v "$command" >/dev/null || {
        echo "Required command not found: $command" >&2
        exit 1
    }
done
docker info >/dev/null
for image in aiops-backend:local aiops-ml-service:local aiops-frontend:local; do
    docker image inspect "$image" >/dev/null
done
for artifact in estimator.joblib metadata.json; do
    if [ ! -r "$MODEL_DIR/$artifact" ]; then
        echo "Missing readable local model artifact: $MODEL_DIR/$artifact" >&2
        exit 1
    fi
done

cleanup() {
    status=$?
    trap - EXIT
    if [ "$status" -ne 0 ]; then
        echo "Smoke test failed. Container diagnostics:" >&2
        for container in "$FRONTEND" "$BACKEND" "$ML" "$DB"; do
            docker logs --tail 80 "$container" >&2 || true
        done
    fi
    # Remove only this invocation's containers and anonymous volumes.
    docker rm -f -v "$FRONTEND" "$BACKEND" "$ML" "$DB" >/dev/null 2>&1 || true
    docker network rm "$NETWORK" >/dev/null 2>&1 || true
    exit "$status"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

wait_healthy() {
    local container="$1"
    local attempt state
    for ((attempt = 0; attempt < 90; attempt++)); do
        state="$(docker inspect --format '{{.State.Status}}/{{if .State.Health}}{{.State.Health.Status}}{{end}}' "$container")"
        case "$state" in
            running/healthy)
                echo "Healthy: $container"
                return 0
                ;;
            exited/*|dead/*|*/unhealthy)
                echo "Container failed health verification: $container ($state)" >&2
                return 1
                ;;
        esac
        sleep 2
    done
    echo "Timed out waiting for $container" >&2
    return 1
}

mapped_url() {
    local container="$1" port="$2" binding
    binding="$(docker port "$container" "$port/tcp")"
    printf 'http://%s' "$binding"
}

echo "[1/5] Starting disposable PostgreSQL"
docker network create "$NETWORK" >/dev/null
docker run -d --name "$DB" --network "$NETWORK" --network-alias postgres \
    -e POSTGRES_DB=aiops_smoke -e POSTGRES_USER=aiops_smoke \
    -e POSTGRES_PASSWORD=disposable_smoke_password \
    --health-cmd='pg_isready -h 127.0.0.1 -U aiops_smoke -d aiops_smoke' \
    --health-interval=2s --health-timeout=4s --health-retries=20 \
    --health-start-period=20s postgres:17 >/dev/null
wait_healthy "$DB"

echo "[2/5] Starting model service"
docker run -d --name "$ML" --network "$NETWORK" --network-alias ml-service \
    --mount "type=bind,source=$MODEL_DIR,target=/models/isolation_forest,readonly" \
    -p 127.0.0.1::8000 aiops-ml-service:local >/dev/null
wait_healthy "$ML"

echo "[3/5] Starting backend and applying Flyway migrations"
docker run -d --name "$BACKEND" --network "$NETWORK" --network-alias backend \
    -e SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/aiops_smoke \
    -e SPRING_DATASOURCE_USERNAME=aiops_smoke \
    -e SPRING_DATASOURCE_PASSWORD=disposable_smoke_password \
    -e AIOPS_ML_URL=http://ml-service:8000 \
    -e AIOPS_DETECTION_SCHEDULING_ENABLED=false \
    -e AIOPS_ML_ANALYSIS_SCHEDULING_ENABLED=false \
    -p 127.0.0.1::8080 aiops-backend:local >/dev/null
wait_healthy "$BACKEND"

echo "[4/5] Starting frontend and checking non-root runtime users"
docker run -d --name "$FRONTEND" --network "$NETWORK" \
    -p 127.0.0.1::8080 aiops-frontend:local >/dev/null
wait_healthy "$FRONTEND"
for container in "$BACKEND" "$ML" "$FRONTEND"; do
    uid="$(docker exec "$container" id -u)"
    if [ "$uid" -eq 0 ]; then
        echo "Unexpected root runtime user: $container" >&2
        exit 1
    fi
    echo "Non-root runtime: $container (UID $uid)"
done

echo "[5/5] Verifying HTTP, model loading, SPA routing and database persistence"
python3 - "$(mapped_url "$ML" 8000)" "$(mapped_url "$BACKEND" 8080)" \
    "$(mapped_url "$FRONTEND" 8080)" <<'PY'
from datetime import datetime, timezone
import json
import sys
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import Request, ProxyHandler, build_opener

ml, backend, frontend = sys.argv[1:]
opener = build_opener(ProxyHandler({}))


def request(base, path, payload=None):
    headers = {"Accept": "application/json, text/html"}
    data = None
    if payload is not None:
        data = json.dumps(payload).encode()
        headers["Content-Type"] = "application/json"
    with opener.open(Request(base + path, data=data, headers=headers), timeout=15) as response:
        return response.status, response.read()


def body_json(base, path):
    status, body = request(base, path)
    if status != 200:
        raise RuntimeError(f"Expected 200 from {path}: {status}")
    return json.loads(body)


def check(condition, description):
    if not condition:
        raise RuntimeError(description)
    print(f"PASS: {description}")


check(body_json(ml, "/health")["status"] == "UP", "ML health")
model = body_json(ml, "/api/v1/ml/model")
check(model["algorithm"] == "IsolationForest" and bool(model["modelVersion"]),
      "Trusted mounted model loads successfully")
check(body_json(backend, "/actuator/health")["status"] == "UP", "Backend health")
check(body_json(frontend, "/actuator/health")["status"] == "UP", "Frontend backend-health proxy")

index_status, index = request(frontend, "/")
route_status, route = request(frontend, "/incidents")
check(index_status == route_status == 200 and index == route and b"<html" in index.lower(),
      "React SPA and direct-route fallback")

service = "container-image-smoke-test"
payload = {
    "serviceName": service,
    "level": "ERROR",
    "message": "Synthetic container smoke test event",
    "timestamp": datetime.now(timezone.utc).isoformat().replace("+00:00", "Z"),
}
status, raw = request(frontend, "/api/v1/logs", payload)
check(status == 201, "Log ingestion through frontend gateway")
created = json.loads(raw)
path = "/api/v1/logs/page?" + urlencode({"serviceName": service, "size": 1, "page": 0})
page = body_json(backend, path)
check(page["totalElements"] == 1 and page["content"][0]["id"] == created["id"],
      "Persisted log can be retrieved from disposable PostgreSQL")
check(body_json(frontend, path)["totalElements"] == 1, "Paginated API query through frontend gateway")

try:
    request(frontend, "/actuator/env")
except HTTPError as error:
    check(error.code == 404, "Unneeded Actuator routes are blocked by the gateway")
else:
    raise RuntimeError("Unexpectedly accessible Actuator route")

print(f"SUCCESS: all image smoke checks passed (model {model['modelVersion']}).")
PY
echo "Temporary smoke-test containers and database volume will now be removed."
