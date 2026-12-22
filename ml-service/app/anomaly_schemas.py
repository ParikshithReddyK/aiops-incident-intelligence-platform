from enum import StrEnum
from math import isclose
from typing import Self

from pydantic import Field, model_validator

from app.schemas import (
    ApiModel,
    FeatureVector,
    LogLevel,
    MAX_BATCH_SIZE,
    MAX_WINDOW_DURATION,
)


MIN_BASELINE_WINDOWS = 5
MAX_BASELINE_WINDOWS = 100


class MetricName(StrEnum):
    ERROR_RATE = "errorRate"
    WARNING_RATE = "warningRate"
    LOGS_PER_MINUTE = "logsPerMinute"


class MetricStatus(StrEnum):
    NORMAL = "NORMAL"
    ANOMALOUS = "ANOMALOUS"
    INSUFFICIENT_DATA = "INSUFFICIENT_DATA"


class AssessmentStatus(StrEnum):
    NO_ANOMALY_DETECTED = "NO_ANOMALY_DETECTED"
    ANOMALY_DETECTED = "ANOMALY_DETECTED"
    INSUFFICIENT_DATA = "INSUFFICIENT_DATA"


def validate_feature_vector(
    vector: FeatureVector,
) -> None:
    """Verify the internal consistency of supplied features."""

    duration = (
        vector.window_end - vector.window_start
    ).total_seconds()

    if not (
        0 < duration <= MAX_WINDOW_DURATION.total_seconds()
    ):
        raise ValueError(
            "Invalid feature window duration"
        )

    if not isclose(
        vector.duration_seconds,
        duration,
    ):
        raise ValueError(
            "Feature duration does not match its time window"
        )

    if vector.total_logs > MAX_BATCH_SIZE:
        raise ValueError(
            "Feature log count exceeds the supported batch size"
        )

    if set(vector.severity_counts) != set(LogLevel):
        raise ValueError(
            "All supported log levels must be present"
        )

    if any(
        count < 0
        for count in vector.severity_counts.values()
    ):
        raise ValueError(
            "Severity counts must not be negative"
        )

    if (
        sum(vector.severity_counts.values())
        != vector.total_logs
    ):
        raise ValueError(
            "Severity counts must match total logs"
        )

    if (
        vector.severity_counts[LogLevel.ERROR]
        != vector.error_count
    ):
        raise ValueError(
            "Error count does not match severity distribution"
        )

    if (
        vector.severity_counts[LogLevel.WARN]
        != vector.warning_count
    ):
        raise ValueError(
            "Warning count does not match severity distribution"
        )

    if vector.unique_message_templates > vector.total_logs:
        raise ValueError(
            "Template count cannot exceed total logs"
        )

    if (
        vector.total_logs > 0
        and vector.unique_message_templates == 0
    ):
        raise ValueError(
            "Non-empty windows must contain a message template"
        )

    expected_error_rate = (
        vector.error_count / vector.total_logs
        if vector.total_logs
        else 0.0
    )

    expected_warning_rate = (
        vector.warning_count / vector.total_logs
        if vector.total_logs
        else 0.0
    )

    expected_logs_per_minute = (
        vector.total_logs * 60 / duration
    )

    if not isclose(
        vector.error_rate,
        expected_error_rate,
        abs_tol=1e-9,
    ):
        raise ValueError(
            "Error rate is inconsistent with event counts"
        )

    if not isclose(
        vector.warning_rate,
        expected_warning_rate,
        abs_tol=1e-9,
    ):
        raise ValueError(
            "Warning rate is inconsistent with event counts"
        )

    if not isclose(
        vector.logs_per_minute,
        expected_logs_per_minute,
        abs_tol=1e-9,
    ):
        raise ValueError(
            "Logs per minute is inconsistent with event counts"
        )


class AnomalyDetectionRequest(ApiModel):
    """Historical baseline and current observation window."""

    baseline: list[FeatureVector] = Field(
        min_length=MIN_BASELINE_WINDOWS,
        max_length=MAX_BASELINE_WINDOWS,
    )

    current: FeatureVector

    @model_validator(mode="after")
    def validate_baseline(self) -> Self:

        validate_feature_vector(self.current)

        current_duration = (
            self.current.window_end
            - self.current.window_start
        )

        previous_end = None

        ordered_baseline = sorted(
            self.baseline,
            key=lambda vector: vector.window_start,
        )

        for vector in ordered_baseline:

            validate_feature_vector(vector)

            if (
                vector.service_name
                != self.current.service_name
            ):
                raise ValueError(
                    "All windows must belong to the same service"
                )

            duration = (
                vector.window_end
                - vector.window_start
            )

            if duration != current_duration:
                raise ValueError(
                    "All windows must have the same duration"
                )

            if vector.window_end > self.current.window_start:
                raise ValueError(
                    "Baseline windows must precede the current window"
                )

            if (
                previous_end is not None
                and vector.window_start < previous_end
            ):
                raise ValueError(
                    "Historical baseline windows must not overlap"
                )

            previous_end = vector.window_end

        return self


class MetricAssessment(ApiModel):
    """Explainable anomaly result for an individual metric."""

    metric: MetricName

    status: MetricStatus

    current_value: float

    baseline_samples: int

    baseline_mean: float | None = None

    baseline_std_dev: float | None = None

    delta: float | None = None

    z_score: float | None = None

    minimum_increase: float

    reason: str


class AnomalyDetectionResponse(ApiModel):
    """Combined anomaly assessment for the current window."""

    service_name: str

    status: AssessmentStatus

    is_anomaly: bool

    assessment_complete: bool

    z_threshold: float

    current: FeatureVector

    assessments: list[MetricAssessment]
