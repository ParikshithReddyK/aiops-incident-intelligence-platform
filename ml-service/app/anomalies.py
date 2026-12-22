from collections.abc import Callable
from math import isclose
from statistics import mean, stdev

from app.anomaly_schemas import (
    AnomalyDetectionRequest,
    AnomalyDetectionResponse,
    AssessmentStatus,
    MetricAssessment,
    MetricName,
    MetricStatus,
    MIN_BASELINE_WINDOWS,
)

from app.schemas import FeatureVector


Z_SCORE_THRESHOLD = 3.0

MIN_LOGS_FOR_RATE_METRIC = 10

MIN_ERROR_RATE_INCREASE = 0.05

MIN_WARNING_RATE_INCREASE = 0.05

MIN_LOG_VOLUME_INCREASE = 1.0


def assess_metric(
    metric: MetricName,
    historical_values: list[float],
    current_value: float,
    minimum_increase: float,
    current_eligible: bool = True,
) -> MetricAssessment:
    """Evaluate an individual metric against its baseline."""

    sample_count = len(historical_values)

    common = {
        "metric": metric,
        "current_value": current_value,
        "baseline_samples": sample_count,
        "minimum_increase": minimum_increase,
    }

    if not current_eligible:
        return MetricAssessment(
            **common,
            status=MetricStatus.INSUFFICIENT_DATA,
            reason=(
                "Current window contains too few logs "
                "for reliable rate analysis"
            ),
        )

    if sample_count < MIN_BASELINE_WINDOWS:
        return MetricAssessment(
            **common,
            status=MetricStatus.INSUFFICIENT_DATA,
            reason=(
                "Insufficient eligible historical windows"
            ),
        )

    baseline_mean = mean(historical_values)

    baseline_std_dev = stdev(historical_values)

    delta = current_value - baseline_mean

    significant_increase = (
        delta >= minimum_increase
        or isclose(delta, minimum_increase)
    )

    if baseline_std_dev == 0.0:

        z_score = None

        is_anomaly = significant_increase

        if is_anomaly:
            reason = (
                "Current value increased significantly "
                "above a constant historical baseline"
            )
        else:
            reason = (
                "No meaningful upward deviation "
                "from constant historical baseline"
            )

    else:

        z_score = delta / baseline_std_dev

        exceeds_threshold = (
            z_score >= Z_SCORE_THRESHOLD
            or isclose(
                z_score,
                Z_SCORE_THRESHOLD,
            )
        )

        is_anomaly = (
            exceeds_threshold
            and significant_increase
        )

        if is_anomaly:
            reason = (
                "Current value exceeds the statistical "
                "threshold and minimum meaningful increase"
            )
        else:
            reason = (
                "No meaningful upward statistical deviation"
            )

    return MetricAssessment(
        **common,

        status=(
            MetricStatus.ANOMALOUS
            if is_anomaly
            else MetricStatus.NORMAL
        ),

        baseline_mean=baseline_mean,

        baseline_std_dev=baseline_std_dev,

        delta=delta,

        z_score=z_score,

        reason=reason,
    )


def assess_rate_metric(
    metric: MetricName,
    request: AnomalyDetectionRequest,
    value_extractor: Callable[[FeatureVector], float],
    minimum_increase: float,
) -> MetricAssessment:
    """Evaluate a rate using sufficiently populated windows."""

    historical_values = [
        value_extractor(vector)
        for vector in request.baseline
        if vector.total_logs >= MIN_LOGS_FOR_RATE_METRIC
    ]

    return assess_metric(
        metric=metric,

        historical_values=historical_values,

        current_value=value_extractor(
            request.current
        ),

        minimum_increase=minimum_increase,

        current_eligible=(
            request.current.total_logs
            >= MIN_LOGS_FOR_RATE_METRIC
        ),
    )


def detect_anomalies(
    request: AnomalyDetectionRequest,
) -> AnomalyDetectionResponse:
    """Evaluate the current window against historical windows."""

    assessments = [
        assess_rate_metric(
            metric=MetricName.ERROR_RATE,
            request=request,
            value_extractor=lambda vector: vector.error_rate,
            minimum_increase=MIN_ERROR_RATE_INCREASE,
        ),

        assess_rate_metric(
            metric=MetricName.WARNING_RATE,
            request=request,
            value_extractor=lambda vector: vector.warning_rate,
            minimum_increase=MIN_WARNING_RATE_INCREASE,
        ),

        assess_metric(
            metric=MetricName.LOGS_PER_MINUTE,

            historical_values=[
                vector.logs_per_minute
                for vector in request.baseline
            ],

            current_value=request.current.logs_per_minute,

            minimum_increase=MIN_LOG_VOLUME_INCREASE,
        ),
    ]

    is_anomaly = any(
        assessment.status == MetricStatus.ANOMALOUS
        for assessment in assessments
    )

    assessment_complete = all(
        assessment.status != MetricStatus.INSUFFICIENT_DATA
        for assessment in assessments
    )

    if is_anomaly:
        status = AssessmentStatus.ANOMALY_DETECTED

    elif not assessment_complete:
        status = AssessmentStatus.INSUFFICIENT_DATA

    else:
        status = AssessmentStatus.NO_ANOMALY_DETECTED

    return AnomalyDetectionResponse(
        service_name=request.current.service_name,

        status=status,

        is_anomaly=is_anomaly,

        assessment_complete=assessment_complete,

        z_threshold=Z_SCORE_THRESHOLD,

        current=request.current,

        assessments=assessments,
    )
