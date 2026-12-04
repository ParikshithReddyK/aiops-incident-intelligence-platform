package com.aiops.incidentplatform.logs.model;

import java.time.Instant;
import java.util.UUID;

public record LogEvent(
        UUID id,
        String serviceName,
        LogLevel level,
        String message,
        Instant timestamp,
        Instant receivedAt
) {
}
