#!/usr/bin/env python3

import base64
import json
import time

from pathlib import Path

from urllib.parse import urlencode
from urllib.request import Request, urlopen
from urllib.error import URLError


ROOT = Path(__file__).resolve().parent.parent

PROMETHEUS = "http://127.0.0.1:9090"

GRAFANA = "http://127.0.0.1:3000"

DASHBOARD_UID = "aiops-operations"

DATASOURCE_UID = "aiops-prometheus"


def get_json(url, headers=None):

    request = Request(
        url,
        headers={
            "Accept": "application/json",
            **(headers or {}),
        },
    )

    with urlopen(
        request,
        timeout=5,
    ) as response:

        return json.load(response)


def query(expression):

    parameters = urlencode({
        "query": expression,
    })

    response = get_json(
        f"{PROMETHEUS}/api/v1/query?{parameters}"
    )

    if response.get("status") != "success":

        raise RuntimeError(
            f"Prometheus query failed: {expression}"
        )

    return response["data"]["result"]


def wait_for_metric(expression, predicate):

    deadline = time.monotonic() + 90

    last_error = None

    while time.monotonic() < deadline:

        try:

            result = query(expression)

            if predicate(result):
                return result

        except (
            URLError,
            RuntimeError,
            ValueError,
            KeyError,
        ) as error:

            last_error = str(error)

        time.sleep(3)

    raise RuntimeError(
        f"Metric not available: {expression}. "
        f"Last error: {last_error}"
    )


def grafana_headers():

    secret_file = ROOT / ".env.monitoring"

    if not secret_file.is_file():

        raise RuntimeError(
            "Grafana environment file is missing."
        )

    password = None

    for line in secret_file.read_text().splitlines():

        if line.startswith(
            "GF_SECURITY_ADMIN_PASSWORD="
        ):

            password = line.split("=", 1)[1].strip()

            break

    if not password:

        raise RuntimeError(
            "Grafana administrator password is missing."
        )

    encoded = base64.b64encode(
        f"admin:{password}".encode()
    ).decode()

    return {
        "Authorization": f"Basic {encoded}",
    }


def require(condition, message):

    if not condition:

        raise RuntimeError(message)


def main():

    print("[1/6] Verifying Prometheus scrape target")

    wait_for_metric(

        'up{job="aiops-backend"}',

        lambda results: any(
            float(item["value"][1]) == 1
            for item in results
        ),
    )

    print("Backend target is UP")

    print()
    print("[2/6] Verifying JVM metrics")

    wait_for_metric(

        'jvm_memory_used_bytes{job="aiops-backend"}',

        bool,
    )

    print("JVM metrics are being collected")

    print()
    print("[3/6] Verifying custom log ingestion metrics")

    wait_for_metric(

        'aiops_logs_ingested_total{job="aiops-backend"}',

        lambda results: any(
            float(item["value"][1]) > 0
            for item in results
        ),
    )

    print("Committed ingestion metrics are being collected")

    print()
    print("[4/6] Verifying Grafana health and data source")

    health = get_json(
        f"{GRAFANA}/api/health"
    )

    require(

        health.get("database") == "ok",

        "Grafana database is not healthy",
    )

    headers = grafana_headers()

    datasource = get_json(

        f"{GRAFANA}/api/datasources/uid/{DATASOURCE_UID}",

        headers,
    )

    require(

        datasource.get("type") == "prometheus",

        "Unexpected Grafana data source type",
    )

    require(

        datasource.get("url") == "http://prometheus:9090",

        "Unexpected Grafana data source URL",
    )

    datasource_health = get_json(

        f"{GRAFANA}/api/datasources/uid/{DATASOURCE_UID}/health",

        headers,
    )

    require(

        str(
            datasource_health.get("status", "")
        ).upper() == "OK",

        "Grafana cannot query Prometheus",
    )

    print("Grafana data source is healthy")

    print()
    print("[5/6] Verifying provisioned dashboard")

    response = get_json(

        f"{GRAFANA}/api/dashboards/uid/{DASHBOARD_UID}",

        headers,
    )

    dashboard = response["dashboard"]

    require(

        dashboard.get("title")
        == "AIOps Operations Dashboard",

        "Unexpected dashboard title",
    )

    panels = dashboard.get("panels", [])

    require(

        len(panels) == 18,

        f"Expected 18 dashboard panels, found {len(panels)}",
    )

    print(f"Dashboard contains {len(panels)} panels")

    print()
    print("[6/6] Executing dashboard PromQL queries")

    query_count = 0

    for panel in panels:

        for target in panel.get("targets", []):

            expression = target.get("expr")

            if not expression:
                continue

            query(expression)

            query_count += 1

    require(

        query_count >= 18,

        "Expected at least 18 dashboard queries",
    )

    print(f"Successfully executed {query_count} queries")

    print()
    print("SUCCESS: Monitoring stack verification passed.")
    print("Grafana: http://127.0.0.1:3000/d/aiops-operations/")
    print("Prometheus: http://127.0.0.1:9090/targets")


if __name__ == "__main__":

    try:

        main()

    except Exception as error:

        raise SystemExit(
            f"Monitoring verification failed: {error}"
        )
