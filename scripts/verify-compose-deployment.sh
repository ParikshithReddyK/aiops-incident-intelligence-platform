#!/usr/bin/env bash
# Read-only verification of the running Compose deployment.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

compose=(docker compose -f docker-compose.yml -f docker-compose.app.yml)
monitoring=false
if [ "$#" -gt 0 ]; then
    if [ "$#" -ne 1 ] || [ "$1" != "--monitoring" ]; then
        echo "Usage: bash scripts/verify-compose-deployment.sh [--monitoring]" >&2
        exit 2
    fi
    monitoring=true
    compose+=(-f docker-compose.monitoring.yml -f docker-compose.app-monitoring.yml)
fi

echo "[1/4] Checking Compose configuration and container health"
"${compose[@]}" config --quiet
for service in postgres ml-service backend frontend; do
    id="$("${compose[@]}" ps -q "$service")"
    if [ -z "$id" ]; then
        echo "Service not running: $service" >&2
        exit 1
    fi
    state="$(docker inspect --format '{{.State.Status}}/{{if .State.Health}}{{.State.Health.Status}}{{end}}' "$id")"
    if [ "$state" != "running/healthy" ]; then
        echo "Unexpected service state: $service ($state)" >&2
        exit 1
    fi
    echo "PASS: $service healthy"
done

echo "[2/4] Checking backend-to-ML service discovery"
"${compose[@]}" exec -T backend curl -fsS --max-time 15 \
    http://ml-service:8000/api/v1/ml/model >/dev/null
echo "PASS: backend can reach the model service by container DNS"

mapped_url() {
    local service="$1" port="$2" binding
    binding="$("${compose[@]}" port "$service" "$port")"
    if [ -z "$binding" ]; then
        echo "Missing port mapping for $service:$port" >&2
        return 1
    fi
    printf 'http://%s' "$binding"
}

ml_url="$(mapped_url ml-service 8000)"
backend_url="$(mapped_url backend 8080)"
frontend_url="$(mapped_url frontend 8080)"
prometheus_url=""
grafana_url=""
if [ "$monitoring" = true ]; then
    prometheus_url="$(mapped_url prometheus 9090)"
    grafana_url="$(mapped_url grafana 3000)"
fi

echo "[3/4] Checking service endpoints, frontend proxy and persisted data"
python3 - "$ml_url" "$backend_url" "$frontend_url" "$prometheus_url" "$grafana_url" <<'PY'
import json
import sys
import time
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import ProxyHandler, build_opener

ml, backend, frontend, prometheus, grafana = sys.argv[1:]
opener = build_opener(ProxyHandler({}))


def request(base, path):
    with opener.open(base + path, timeout=10) as response:
        if response.status != 200:
            raise RuntimeError(f"Unexpected status from {base}{path}: {response.status}")
        return response.read()


def get_json(base, path):
    return json.loads(request(base, path))


def check(condition, message):
    if not condition:
        raise RuntimeError(message)
    print(f"PASS: {message}")


def page(base, path):
    result = get_json(base, path)
    check(
        isinstance(result.get("content"), list)
        and type(result.get("totalElements")) is int
        and result["totalElements"] >= 0
        and result.get("size") == 1
        and len(result["content"]) <= 1,
        f"Valid paginated response from {base}{path}",
    )
    return result


check(get_json(ml, "/health")["status"] == "UP", "ML liveness")
model = get_json(ml, "/api/v1/ml/model")
check(model["algorithm"] == "IsolationForest" and bool(model["modelVersion"]),
      "Mounted model is available")
check(get_json(backend, "/actuator/health")["status"] == "UP", "Backend health")
check(get_json(frontend, "/actuator/health")["status"] == "UP", "Gateway health proxy")
check(request(frontend, "/healthz").strip() == b"OK", "Frontend liveness")
index = request(frontend, "/")
check(b"<html" in index.lower() and request(frontend, "/incidents") == index,
      "Frontend SPA direct routing")

for path, title in (
    ("/api/v1/logs/page?page=0&size=1", "Log events"),
    ("/api/v1/incidents?page=0&size=1", "Incidents"),
):
    result = page(backend, path)
    print(f"  {title} currently persisted: {result['totalElements']}")
    page(frontend, path)

# Counts can change between independent GETs; do not require equality if
# ingestion or incident processing is happening while verification runs.
try:
    request(frontend, "/actuator/prometheus")
except HTTPError as error:
    check(error.code == 404, "Prometheus metrics are not exposed by the frontend gateway")
else:
    raise RuntimeError("Unexpected Actuator route exposed by frontend")

print("[4/4] Checking optional monitoring")
if prometheus and grafana:
    # Wait for the new target to be discovered and scraped after recreation.
    last_error = None
    for _ in range(20):
        try:
            request(prometheus, "/-/ready")
            targets = get_json(prometheus, "/api/v1/targets")["data"]["activeTargets"]
            healthy = any(
                t.get("labels", {}).get("job") == "aiops-backend"
                and t.get("scrapeUrl") == "http://backend:8080/actuator/prometheus"
                and t.get("health") == "up"
                for t in targets
            )
            if healthy:
                query = urlencode({"query": 'up{job="aiops-backend",instance="backend:8080"}'})
                response = get_json(prometheus, "/api/v1/query?" + query)
                samples = response["data"]["result"]
                if response["status"] == "success" and any(s["value"][1] == "1" for s in samples):
                    check(True, "Prometheus is scraping containerized backend metrics")
                    check(get_json(grafana, "/api/health").get("database") == "ok", "Grafana database health")
                    break
        except (HTTPError, URLError, TimeoutError, RuntimeError, KeyError, ValueError) as error:
            last_error = error
        time.sleep(3)
    else:
        raise RuntimeError(f"Monitoring target did not become healthy: {last_error or 'backend target is down'}")
else:
    print("Monitoring checks skipped (use --monitoring to enable).")

print(f"SUCCESS: Compose deployment verified (model {model['modelVersion']}).")
PY
