from datetime import timedelta
from enum import StrEnum
from typing import Annotated, Self
from uuid import UUID

from pydantic import (
    AwareDatetime,
    BaseModel,
    ConfigDict,
    Field,
    StringConstraints,
    model_validator,
)
from pydantic.alias_generators import to_camel


MAX_BATCH_SIZE = 5_000
MAX_WINDOW_DURATION = timedelta(hours=1)

ServiceName = Annotated[
    str,
    StringConstraints(
        strip_whitespace=True,
        min_length=1,
        max_length=255,
    ),
]

LogMessage = Annotated[
    str,
    StringConstraints(
        strip_whitespace=True,
        min_length=1,
        max_length=10_000,
    ),
]


class ApiModel(BaseModel):
    """Common API model supporting camelCase JSON fields."""

    model_config = ConfigDict(
        alias_generator=to_camel,
        validate_by_name=True,
        validate_by_alias=True,
        extra="forbid",
    )


class LogLevel(StrEnum):
    TRACE = "TRACE"
    DEBUG = "DEBUG"
    INFO = "INFO"
    WARN = "WARN"
    ERROR = "ERROR"


class LogSample(ApiModel):
    """Log event received for analytical processing."""

    id: UUID | None = None
    service_name: ServiceName
    level: LogLevel
    message: LogMessage
    timestamp: AwareDatetime
    received_at: AwareDatetime | None = None


class FeatureExtractionRequest(ApiModel):
    """Log events belonging to a single service and time window."""

    service_name: ServiceName
    window_start: AwareDatetime
    window_end: AwareDatetime

    logs: list[LogSample] = Field(
        max_length=MAX_BATCH_SIZE
    )

    @model_validator(mode="after")
    def validate_log_window(self) -> Self:

        if self.window_start >= self.window_end:
            raise ValueError(
                "windowStart must be before windowEnd"
            )

        duration = self.window_end - self.window_start

        if duration > MAX_WINDOW_DURATION:
            raise ValueError(
                "Window duration must not exceed one hour"
            )

        seen_ids: set[UUID] = set()

        for log in self.logs:

            if log.service_name != self.service_name:
                raise ValueError(
                    "All logs must belong to the requested service"
                )

            if not (
                self.window_start
                <= log.timestamp
                < self.window_end
            ):
                raise ValueError(
                    "All logs must belong to the requested time window"
                )

            if log.id is not None:

                if log.id in seen_ids:
                    raise ValueError(
                        "Duplicate log event IDs are not allowed"
                    )

                seen_ids.add(log.id)

        return self


class FeatureVector(ApiModel):
    """Numerical representation of a service's log window."""

    service_name: ServiceName
    window_start: AwareDatetime
    window_end: AwareDatetime

    duration_seconds: float = Field(gt=0)

    total_logs: int = Field(ge=0)
    error_count: int = Field(ge=0)
    warning_count: int = Field(ge=0)

    error_rate: float = Field(ge=0, le=1)
    warning_rate: float = Field(ge=0, le=1)

    logs_per_minute: float = Field(ge=0)

    unique_message_templates: int = Field(ge=0)

    severity_counts: dict[LogLevel, int]
