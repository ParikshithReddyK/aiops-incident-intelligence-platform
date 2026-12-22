from datetime import UTC, datetime, timedelta

import pytest

from fastapi.testclient import TestClient

from app.features import extract_features
from app.main import app
from app.schemas import FeatureExtractionRequest


client = TestClient(app)

ENDPOINT = "/api/v1/anomalies/detect"

SERVICE = "payment-service"

BASE_TIME = datetime(
    2026, 12, 22, 10, 0,
    tzinfo=UTC,
)


def make_feature_window(
    index,
    total=20,
    errors=1,
    warnings=1,
    service=SERVICE,
    window_minutes=5,
):
    start = BASE_TIME + timedelta(
        minutes=index * 5
    )

    end = start + timedelta(
        minutes=window_minutes
    )

    levels = (
        ["ERROR"] * errors
        + ["WARN"] * warnings
        + ["INFO"] * (total - errors - warnings)
    )

    logs = [
        {
            "serviceName": service,
            "level": level,
            "message": f"Synthetic {level} event",
            "timestamp": start,
        }
        for level in levels
    ]

    request = FeatureExtractionRequest(
        service_name=service,
        window_start=start,
        window_end=end,
        logs=logs,
    )

    return extract_features(
        request
    ).model_dump(
        mode="json",
        by_alias=True,
    )


def make_baseline(**kwargs):
    return [
        make_feature_window(index, **kwargs)
        for index in range(5)
    ]


def assess(baseline, current):

    response = client.post(
        ENDPOINT,
        json={
            "baseline": baseline,
            "current": current,
        },
    )

    assert response.status_code == 200

    return response.json()


def metric_result(result, metric):

    return next(
        assessment
        for assessment in result["assessments"]
        if assessment["metric"] == metric
    )


def test_normal_service_behavior():

    result = assess(
        make_baseline(),
        make_feature_window(5),
    )

    assert result["isAnomaly"] is False

    assert result["assessmentComplete"] is True

    assert result["status"] == "NO_ANOMALY_DETECTED"

    assert all(
        metric["status"] == "NORMAL"
        for metric in result["assessments"]
    )


def test_detects_error_spike_with_constant_baseline():

    result = assess(
        make_baseline(),
        make_feature_window(5, errors=10),
    )

    error = metric_result(result, "errorRate")

    assert result["isAnomaly"] is True

    assert result["status"] == "ANOMALY_DETECTED"

    assert error["status"] == "ANOMALOUS"

    assert error["baselineMean"] == pytest.approx(0.05)

    assert error["baselineStdDev"] == 0.0

    assert error["zScore"] is None

    assert error["delta"] == pytest.approx(0.45)


def test_detects_error_spike_using_z_score():

    baseline = [
        make_feature_window(index, errors=errors)
        for index, errors in enumerate(
            [1, 2, 1, 2, 1]
        )
    ]

    result = assess(
        baseline,
        make_feature_window(5, errors=10),
    )

    error = metric_result(result, "errorRate")

    assert error["status"] == "ANOMALOUS"

    assert error["baselineMean"] == pytest.approx(0.07)

    assert error["baselineStdDev"] > 0

    assert error["zScore"] > 3.0


def test_detects_warning_rate_spike():

    result = assess(
        make_baseline(),
        make_feature_window(5, warnings=12),
    )

    warning = metric_result(
        result,
        "warningRate",
    )

    assert result["isAnomaly"] is True

    assert warning["status"] == "ANOMALOUS"


def test_detects_log_volume_spike():

    result = assess(
        make_baseline(),
        make_feature_window(5, total=100),
    )

    volume = metric_result(
        result,
        "logsPerMinute",
    )

    assert result["isAnomaly"] is True

    assert volume["status"] == "ANOMALOUS"

    assert volume["baselineMean"] == pytest.approx(4.0)

    assert volume["currentValue"] == pytest.approx(20.0)


def test_ignores_small_absolute_increase():

    result = assess(
        make_baseline(total=100),
        make_feature_window(
            5,
            total=100,
            errors=2,
        ),
    )

    error = metric_result(
        result,
        "errorRate",
    )

    assert result["isAnomaly"] is False

    assert error["status"] == "NORMAL"

    assert error["delta"] == pytest.approx(0.01)


def test_ignores_downward_deviation():

    result = assess(
        make_baseline(
            total=20,
            errors=0,
            warnings=0,
        ),
        make_feature_window(
            5,
            total=10,
            errors=0,
            warnings=0,
        ),
    )

    volume = metric_result(
        result,
        "logsPerMinute",
    )

    assert result["isAnomaly"] is False

    assert volume["status"] == "NORMAL"

    assert volume["delta"] < 0


def test_insufficient_historical_logs_for_rate_analysis():

    result = assess(
        make_baseline(
            total=5,
            errors=0,
            warnings=0,
        ),
        make_feature_window(5),
    )

    error = metric_result(
        result,
        "errorRate",
    )

    warning = metric_result(
        result,
        "warningRate",
    )

    volume = metric_result(
        result,
        "logsPerMinute",
    )

    assert error["status"] == "INSUFFICIENT_DATA"

    assert warning["status"] == "INSUFFICIENT_DATA"

    assert error["baselineSamples"] == 0

    assert volume["status"] == "ANOMALOUS"

    assert result["assessmentComplete"] is False

    assert result["isAnomaly"] is True


def test_insufficient_current_logs_for_rate_analysis():

    result = assess(
        make_baseline(),
        make_feature_window(
            5,
            total=5,
        ),
    )

    assert result["status"] == "INSUFFICIENT_DATA"

    assert result["isAnomaly"] is False

    assert result["assessmentComplete"] is False

    assert metric_result(
        result,
        "errorRate",
    )["status"] == "INSUFFICIENT_DATA"


def test_baseline_order_does_not_change_result():

    baseline = make_baseline()

    current = make_feature_window(
        5,
        errors=10,
    )

    first = assess(
        baseline,
        current,
    )

    second = assess(
        list(reversed(baseline)),
        current,
    )

    assert first == second


@pytest.mark.parametrize(
    "case",
    [
        "insufficient-baseline",
        "mixed-services",
        "current-window-leakage",
        "overlapping-baseline",
        "inconsistent-counts",
        "inconsistent-rate",
        "different-window-duration",
    ],
)
def test_rejects_invalid_anomaly_requests(case):

    baseline = make_baseline()

    current = make_feature_window(5)

    if case == "insufficient-baseline":
        baseline = baseline[:4]

    elif case == "mixed-services":
        baseline[0] = make_feature_window(
            0,
            service="order-service",
        )

    elif case == "current-window-leakage":
        baseline[4] = make_feature_window(5)

    elif case == "overlapping-baseline":
        baseline[1] = baseline[0].copy()

    elif case == "inconsistent-counts":
        current["totalLogs"] = 999

    elif case == "inconsistent-rate":
        current["errorRate"] = 0.99

    elif case == "different-window-duration":
        baseline[0] = make_feature_window(
            0,
            window_minutes=10,
        )

    response = client.post(
        ENDPOINT,
        json={
            "baseline": baseline,
            "current": current,
        },
    )

    assert response.status_code == 422
