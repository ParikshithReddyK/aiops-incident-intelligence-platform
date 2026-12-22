from collections import Counter
from datetime import UTC

from app.preprocessing import normalize_message

from app.schemas import (
    FeatureExtractionRequest,
    FeatureVector,
    LogLevel,
)


def extract_features(
    request: FeatureExtractionRequest,
) -> FeatureVector:
    """
    Extract numerical features from a validated log window.

    This operation is deterministic and does not require
    database access or mutable application state.
    """

    total_logs = len(request.logs)

    duration_seconds = (
        request.window_end - request.window_start
    ).total_seconds()

    level_counts = Counter(
        log.level
        for log in request.logs
    )

    severity_counts = {
        level: level_counts[level]
        for level in LogLevel
    }

    error_count = severity_counts[LogLevel.ERROR]

    warning_count = severity_counts[LogLevel.WARN]

    error_rate = (
        error_count / total_logs
        if total_logs
        else 0.0
    )

    warning_rate = (
        warning_count / total_logs
        if total_logs
        else 0.0
    )

    logs_per_minute = (
        total_logs * 60 / duration_seconds
    )

    message_templates = {
        normalize_message(log.message)
        for log in request.logs
    }

    return FeatureVector(
        service_name=request.service_name,

        window_start=request.window_start.astimezone(
            UTC
        ),

        window_end=request.window_end.astimezone(
            UTC
        ),

        duration_seconds=duration_seconds,

        total_logs=total_logs,

        error_count=error_count,

        warning_count=warning_count,

        error_rate=error_rate,

        warning_rate=warning_rate,

        logs_per_minute=logs_per_minute,

        unique_message_templates=len(
            message_templates
        ),

        severity_counts=severity_counts,
    )
