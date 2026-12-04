package com.aiops.incidentplatform.logs.dto;

import com.aiops.incidentplatform.logs.model.LogLevel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record LogIngestionRequest(

        @NotBlank(message = "Service name is required")
        @Size(max = 100, message = "Service name must not exceed 100 characters")
        String serviceName,

        @NotNull(message = "Log level is required")
        LogLevel level,

        @NotBlank(message = "Log message is required")
        @Size(max = 10000, message = "Log message must not exceed 10000 characters")
        String message,

        @NotNull(message = "Timestamp is required")
        Instant timestamp

) {
}
