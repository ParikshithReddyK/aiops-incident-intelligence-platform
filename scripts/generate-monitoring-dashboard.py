#!/usr/bin/env python3

import argparse
import json
from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent

OUTPUT = (
    ROOT
    / "monitoring"
    / "grafana"
    / "dashboards"
    / "aiops-operations.json"
)

DATASOURCE = {
    "type": "prometheus",
    "uid": "aiops-prometheus",
}

JOB = 'job="aiops-backend"'

API_FILTER = JOB + ',uri!~"/actuator.*"'


def rate(metric, labels=JOB, group=None):

    expression = f'rate({metric}{{{labels}}}[5m])'

    if group:
        return f"sum by ({group}) ({expression})"

    return f"sum({expression})"


def latency_percentile(percentile):

    buckets = rate(
        "http_server_requests_seconds_bucket",
        API_FILTER,
        "le",
    )

    return f"histogram_quantile({percentile}, {buckets})"


def average_duration(metric, group=None):

    total = rate(
        f"{metric}_seconds_sum",
        group=group,
    )

    count = rate(
        f"{metric}_seconds_count",
        group=group,
    )

    return f"({total}) / ({count})"


def target(expression, legend, ref_id, instant=False):

    return {
        "refId": ref_id,
        "datasource": DATASOURCE,
        "editorMode": "code",
        "expr": expression,
        "legendFormat": legend,
        "instant": instant,
        "range": not instant,
    }


def panel(
    panel_id,
    title,
    description,
    x,
    y,
    width,
    height,
    expressions,
    unit="none",
    panel_type="timeseries",
):

    is_stat = panel_type == "stat"

    result = {
        "id": panel_id,
        "title": title,
        "description": description,
        "type": panel_type,
        "datasource": DATASOURCE,
        "gridPos": {
            "x": x,
            "y": y,
            "w": width,
            "h": height,
        },
        "fieldConfig": {
            "defaults": {
                "unit": unit,
                "color": {
                    "mode": "palette-classic",
                },
            },
            "overrides": [],
        },
        "targets": [
            target(
                expression,
                legend,
                chr(ord("A") + index),
                instant=is_stat,
            )
            for index, (expression, legend)
            in enumerate(expressions)
        ],
    }

    if is_stat:

        result["options"] = {
            "reduceOptions": {
                "values": False,
                "calcs": ["lastNotNull"],
                "fields": "",
            },
            "orientation": "auto",
            "textMode": "auto",
            "colorMode": "value",
            "graphMode": "none",
            "justifyMode": "auto",
        }

    else:

        result["options"] = {
            "legend": {
                "displayMode": "list",
                "placement": "bottom",
                "showLegend": True,
            },
            "tooltip": {
                "mode": "multi",
                "sort": "desc",
            },
        }

    return result


def build_dashboard():

    panels = [

        panel(
            1,
            "Backend availability",
            "Prometheus scrape availability, not a full application readiness check.",
            0, 0, 6, 4,
            [
                (f'up{{{JOB}}}', "Backend"),
            ],
            panel_type="stat",
        ),

        panel(
            2,
            "API requests per second",
            "Application HTTP request rate excluding Actuator endpoints.",
            6, 0, 6, 4,
            [
                (
                    rate(
                        "http_server_requests_seconds_count",
                        API_FILTER,
                    ),
                    "Requests",
                ),
            ],
            unit="ops",
            panel_type="stat",
        ),

        panel(
            3,
            "P95 API response latency",
            "Approximate 95th percentile from HTTP histogram buckets.",
            12, 0, 6, 4,
            [
                (latency_percentile(0.95), "P95"),
            ],
            unit="s",
            panel_type="stat",
        ),

        panel(
            4,
            "JVM heap memory used",
            "Combined memory used across JVM heap pools.",
            18, 0, 6, 4,
            [
                (
                    f'sum(jvm_memory_used_bytes{{{JOB},area="heap"}})',
                    "Heap used",
                ),
            ],
            unit="bytes",
            panel_type="stat",
        ),

        panel(
            5,
            "HTTP request rate by status",
            "Application requests grouped by HTTP response status.",
            0, 4, 12, 8,
            [
                (
                    rate(
                        "http_server_requests_seconds_count",
                        API_FILTER,
                        "status",
                    ),
                    "{{status}}",
                ),
            ],
            unit="ops",
        ),

        panel(
            6,
            "HTTP response latency percentiles",
            "P50 and P95 latency estimates from server-side histograms.",
            12, 4, 12, 8,
            [
                (latency_percentile(0.50), "P50"),
                (latency_percentile(0.95), "P95"),
            ],
            unit="s",
        ),

        panel(
            7,
            "Committed log ingestion rate",
            "Successful committed ingestion operations by log severity.",
            0, 12, 12, 8,
            [
                (
                    rate(
                        "aiops_logs_ingested_total",
                        group="level",
                    ),
                    "{{level}}",
                ),
            ],
            unit="ops",
        ),

        panel(
            8,
            "Incident creation rate",
            "New rule-based and ML incidents, excluding duplicates.",
            12, 12, 12, 8,
            [
                (
                    rate("aiops_incidents_detected_total"),
                    "Rule-based",
                ),
                (
                    rate(
                        "aiops_ml_incidents_total",
                        JOB + ',outcome="created"',
                    ),
                    "ML",
                ),
            ],
            unit="ops",
        ),

        panel(
            9,
            "ML requests and outcomes",
            "Python intelligence requests grouped by operation and outcome.",
            0, 20, 12, 8,
            [
                (
                    rate(
                        "aiops_ml_requests_total",
                        group="operation, outcome",
                    ),
                    "{{operation}} / {{outcome}}",
                ),
            ],
            unit="ops",
        ),

        panel(
            10,
            "Mean model inference duration",
            "Average model prediction duration including response validation.",
            12, 20, 12, 8,
            [
                (
                    average_duration(
                        "aiops_ml_inference_duration",
                        group="outcome",
                    ),
                    "{{outcome}}",
                ),
            ],
            unit="s",
        ),

        panel(
            11,
            "ML incident evaluation outcomes",
            "Service evaluations grouped by creation, duplicate and other outcomes.",
            0, 28, 12, 8,
            [
                (
                    rate(
                        "aiops_ml_incidents_total",
                        group="outcome",
                    ),
                    "{{outcome}}",
                ),
            ],
            unit="ops",
        ),

        panel(
            12,
            "Hybrid detection decisions",
            "Hybrid assessments by mode, decision and trigger before persistence.",
            12, 28, 12, 8,
            [
                (
                    rate(
                        "aiops_ml_assessments_total",
                        group="mode, decision, trigger",
                    ),
                    "{{mode}} / {{decision}} / {{trigger}}",
                ),
            ],
            unit="ops",
        ),

        panel(
            13,
            "Root cause analysis outcomes",
            "RCA executions by result, insufficient evidence or failure.",
            0, 36, 12, 8,
            [
                (
                    rate(
                        "aiops_rca_requests_total",
                        group="outcome",
                    ),
                    "{{outcome}}",
                ),
            ],
            unit="ops",
        ),

        panel(
            14,
            "Mean RCA execution duration",
            "Average root cause analysis service execution time.",
            12, 36, 12, 8,
            [
                (
                    average_duration(
                        "aiops_rca_duration",
                        group="outcome",
                    ),
                    "{{outcome}}",
                ),
            ],
            unit="s",
        ),

        panel(
            15,
            "JVM heap memory",
            "Used and committed JVM heap memory.",
            0, 44, 12, 8,
            [
                (
                    f'sum(jvm_memory_used_bytes{{{JOB},area="heap"}})',
                    "Used",
                ),
                (
                    f'sum(jvm_memory_committed_bytes{{{JOB},area="heap"}})',
                    "Committed",
                ),
            ],
            unit="bytes",
        ),

        panel(
            16,
            "Database connection pool",
            "Active, idle and maximum HikariCP connections.",
            12, 44, 12, 8,
            [
                (
                    f'sum(hikaricp_connections_active{{{JOB}}})',
                    "Active",
                ),
                (
                    f'sum(hikaricp_connections_idle{{{JOB}}})',
                    "Idle",
                ),
                (
                    f'sum(hikaricp_connections_max{{{JOB}}})',
                    "Maximum",
                ),
            ],
        ),

        panel(
            17,
            "CPU utilization",
            "Application process and system CPU utilization.",
            0, 52, 12, 8,
            [
                (
                    f'process_cpu_usage{{{JOB}}}',
                    "Process",
                ),
                (
                    f'system_cpu_usage{{{JOB}}}',
                    "System",
                ),
            ],
            unit="percentunit",
        ),

        panel(
            18,
            "Mean detection execution duration",
            "Average duration of rule-based and ML detection runs.",
            12, 52, 12, 8,
            [
                (
                    average_duration(
                        "aiops_detection_duration"
                    ),
                    "Rule-based",
                ),
                (
                    average_duration(
                        "aiops_ml_detection_duration"
                    ),
                    "ML",
                ),
            ],
            unit="s",
        ),
    ]

    availability = panels[0]["fieldConfig"]["defaults"]

    availability["color"] = {
        "mode": "thresholds",
    }

    availability["thresholds"] = {
        "mode": "absolute",
        "steps": [
            {"color": "red", "value": None},
            {"color": "green", "value": 1},
        ],
    }

    availability["mappings"] = [
        {
            "type": "value",
            "options": {
                "0": {
                    "text": "DOWN",
                    "color": "red",
                },
                "1": {
                    "text": "UP",
                    "color": "green",
                },
            },
        },
    ]

    return {
        "id": None,
        "uid": "aiops-operations",
        "title": "AIOps Operations Dashboard",
        "description": (
            "Backend, incident detection, machine learning "
            "and root cause analysis operational metrics."
        ),
        "tags": [
            "aiops",
            "observability",
            "mlops",
        ],
        "timezone": "browser",
        "schemaVersion": 39,
        "version": 1,
        "editable": False,
        "refresh": "15s",
        "time": {
            "from": "now-30m",
            "to": "now",
        },
        "timepicker": {},
        "templating": {"list": []},
        "annotations": {"list": []},
        "links": [],
        "panels": panels,
    }


def main():

    parser = argparse.ArgumentParser()

    parser.add_argument(
        "--check",
        action="store_true",
        help="Verify that the committed dashboard matches the generator.",
    )

    arguments = parser.parse_args()

    dashboard = build_dashboard()

    content = (
        json.dumps(
            dashboard,
            indent=2,
            ensure_ascii=False,
        )
        + "\n"
    )

    if arguments.check:

        if not OUTPUT.is_file():

            raise SystemExit(
                "Generated dashboard is missing."
            )

        if OUTPUT.read_text(encoding="utf-8") != content:

            raise SystemExit(
                "Dashboard differs from the generator."
            )

        print(
            f"Dashboard verification passed: "
            f"{len(dashboard['panels'])} panels"
        )

        return

    OUTPUT.parent.mkdir(
        parents=True,
        exist_ok=True,
    )

    OUTPUT.write_text(
        content,
        encoding="utf-8",
    )

    print(
        f"Generated {len(dashboard['panels'])} panels: "
        f"{OUTPUT}"
    )


if __name__ == "__main__":
    main()
