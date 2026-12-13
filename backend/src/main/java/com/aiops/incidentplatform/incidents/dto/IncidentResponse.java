
package com.aiops.incidentplatform.incidents.dto;

import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.model.IncidentStatus;

import java.time.Instant;
import java.util.UUID;

public record IncidentResponse(
        UUID id,
        String serviceName,
        String ruleCode,
        String title,
        String description,
        IncidentSeverity severity,
        IncidentStatus status,
        long eventCount,
        Instant windowStart,
        Instant windowEnd,
        Instant detectedAt
) {
}
