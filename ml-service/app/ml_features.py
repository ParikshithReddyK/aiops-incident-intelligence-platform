"""Shared feature contract for ML training and inference."""

import math

from app.schemas import FeatureVector


FEATURE_SCHEMA_VERSION = "1.0"

FEATURE_NAMES = (
    "error_rate",
    "warning_rate",
    "logs_per_minute",
    "unique_template_ratio",
)

WINDOW_DURATION_SECONDS = 300
MINIMUM_LOG_COUNT = 10
MAXIMUM_LOG_COUNT = 5000


def feature_values(
    vector: FeatureVector,
) -> tuple[float, ...]:
    """Convert an eligible feature vector into model inputs."""

    duration = (
        vector.window_end - vector.window_start
    ).total_seconds()

    if (
        duration != WINDOW_DURATION_SECONDS
        or vector.duration_seconds != WINDOW_DURATION_SECONDS
    ):
        raise ValueError(
            "ML feature extraction requires a five-minute window"
        )

    total = vector.total_logs

    if not MINIMUM_LOG_COUNT <= total <= MAXIMUM_LOG_COUNT:
        raise ValueError(
            "ML feature extraction requires between "
            "10 and 5000 logs per window"
        )

    errors = vector.error_count
    warnings = vector.warning_count
    templates = vector.unique_message_templates

    if errors < 0 or warnings < 0:
        raise ValueError(
            "Severity counts must not be negative"
        )

    if errors + warnings > total:
        raise ValueError(
            "Error and warning counts exceed total logs"
        )

    if not 1 <= templates <= total:
        raise ValueError(
            "Unique template count must be between "
            "one and total logs"
        )

    values = (
        errors / total,
        warnings / total,
        total / (duration / 60),
        templates / total,
    )

    if not all(math.isfinite(value) for value in values):
        raise ValueError(
            "ML feature values must be finite"
        )

    return values
