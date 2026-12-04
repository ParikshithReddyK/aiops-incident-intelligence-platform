package com.aiops.incidentplatform.logs.dto;

import com.aiops.incidentplatform.logs.model.LogLevel;

import java.time.Instant;
import java.util.UUID;

public record LogIngestionResponse(
        UUID id,
        String serviceName,
        LogLevel level,
        String message,
        Instant timestamp,
        Instant receivedAt
) {
}
