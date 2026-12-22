import pytest

from fastapi.testclient import TestClient

from app.main import app
from app.preprocessing import normalize_message


client = TestClient(app)

ENDPOINT = "/api/v1/features/extract"

SERVICE = "payment-service"

START = "2026-12-22T10:00:00Z"
END = "2026-12-22T10:05:00Z"

EVENT_ID = "00000000-0000-0000-0000-000000000001"


def make_log(
    level="INFO",
    message="Request completed",
    timestamp="2026-12-22T10:01:00Z",
    **overrides,
):
    log = {
        "serviceName": SERVICE,
        "level": level,
        "message": message,
        "timestamp": timestamp,
    }

    log.update(overrides)

    return log


def make_payload(logs, **overrides):
    payload = {
        "serviceName": SERVICE,
        "windowStart": START,
        "windowEnd": END,
        "logs": logs,
    }

    payload.update(overrides)

    return payload


@pytest.mark.parametrize(
    ("message", "expected"),
    [
        (
            "  Payment 102 FAILED  ",
            "payment [num] failed",
        ),
        (
            "Request 250 completed in 900 ms",
            "request [num] completed in [num] ms",
        ),
        (
            "Request 550e8400-e29b-41d4-a716-446655440000 failed",
            "request [uuid] failed",
        ),
    ],
)
def test_normalize_message(message, expected):

    assert normalize_message(message) == expected


def test_extract_features_for_mixed_log_levels():

    logs = [
        make_log("ERROR", "Payment 102 failed"),
        make_log("ERROR", "Payment 103 failed"),
        make_log("WARN", "Slow database response"),
        make_log("INFO", "Request completed"),
        make_log("DEBUG", "Connection acquired"),
    ]

    response = client.post(
        ENDPOINT,
        json=make_payload(logs),
    )

    assert response.status_code == 200

    result = response.json()

    assert result["serviceName"] == SERVICE
    assert result["durationSeconds"] == 300

    assert result["totalLogs"] == 5
    assert result["errorCount"] == 2
    assert result["warningCount"] == 1

    assert result["errorRate"] == pytest.approx(0.4)
    assert result["warningRate"] == pytest.approx(0.2)

    assert result["logsPerMinute"] == pytest.approx(1.0)

    assert result["uniqueMessageTemplates"] == 4

    assert result["severityCounts"] == {
        "TRACE": 0,
        "DEBUG": 1,
        "INFO": 1,
        "WARN": 1,
        "ERROR": 2,
    }


def test_extract_features_for_empty_window():

    response = client.post(
        ENDPOINT,
        json=make_payload([]),
    )

    assert response.status_code == 200

    result = response.json()

    assert result["totalLogs"] == 0
    assert result["errorCount"] == 0
    assert result["warningCount"] == 0
    assert result["errorRate"] == 0.0
    assert result["warningRate"] == 0.0
    assert result["logsPerMinute"] == 0.0
    assert result["uniqueMessageTemplates"] == 0

    assert all(
        count == 0
        for count in result["severityCounts"].values()
    )


def test_accepts_timezone_offsets_and_java_metadata():

    logs = [
        make_log(
            timestamp="2026-12-22T15:30:00+05:30",
            id=EVENT_ID,
            receivedAt="2026-12-22T10:00:01Z",
        )
    ]

    payload = make_payload(
        logs,
        windowStart="2026-12-22T15:30:00+05:30",
        windowEnd="2026-12-22T15:35:00+05:30",
    )

    response = client.post(
        ENDPOINT,
        json=payload,
    )

    assert response.status_code == 200

    result = response.json()

    assert result["totalLogs"] == 1
    assert result["windowStart"] == START
    assert result["windowEnd"] == END


def test_feature_extraction_is_order_independent():

    logs = [
        make_log("ERROR", "Payment 102 failed"),
        make_log("WARN", "Slow response"),
        make_log("INFO", "Request completed"),
    ]

    first = client.post(
        ENDPOINT,
        json=make_payload(logs),
    )

    second = client.post(
        ENDPOINT,
        json=make_payload(list(reversed(logs))),
    )

    assert first.status_code == 200
    assert second.status_code == 200

    assert first.json() == second.json()


@pytest.mark.parametrize(
    "changes",
    [
        {"windowEnd": START},
        {"windowEnd": "2026-12-22T09:59:00Z"},
        {"windowEnd": "2026-12-22T12:00:00Z"},
        {"windowStart": "2026-12-22T10:00:00"},
        {"serviceName": "   "},
        {
            "logs": [
                make_log(
                    timestamp="2026-12-22T09:59:59Z"
                )
            ]
        },
        {
            "logs": [
                make_log(timestamp=END)
            ]
        },
        {
            "logs": [
                make_log(serviceName="order-service")
            ]
        },
        {
            "logs": [
                make_log(level="INVALID")
            ]
        },
        {
            "logs": [
                make_log(message="   ")
            ]
        },
        {
            "logs": [
                make_log(
                    timestamp="2026-12-22T10:01:00"
                )
            ]
        },
        {
            "logs": [
                make_log(id=EVENT_ID),
                make_log(id=EVENT_ID),
            ]
        },
        {
            "logs": [make_log()] * 5001
        },
    ],
    ids=[
        "equal-window-boundaries",
        "reversed-window",
        "oversized-window",
        "missing-window-timezone",
        "blank-service-name",
        "event-before-window",
        "event-at-exclusive-end",
        "mixed-services",
        "invalid-log-level",
        "blank-message",
        "missing-event-timezone",
        "duplicate-event-id",
        "oversized-batch",
    ],
)
def test_rejects_invalid_feature_requests(changes):

    payload = make_payload([])

    payload.update(changes)

    response = client.post(
        ENDPOINT,
        json=payload,
    )

    assert response.status_code == 422


def test_validation_error_does_not_echo_log_messages():

    payload = make_payload(
        [
            make_log(
                message="synthetic-secret-value",
                serviceName="another-service",
            )
        ]
    )

    response = client.post(
        ENDPOINT,
        json=payload,
    )

    assert response.status_code == 422

    assert "synthetic-secret-value" not in response.text

    assert "detail" in response.json()
