
package com.aiops.incidentplatform.incidents.correlation;

import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.model.IncidentStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record IncidentCorrelationResponse(

        UUID incidentId,
        String serviceName,
        Instant windowStart,
        Instant windowEnd,
        int maxGapMinutes,
        String correlationType,
        List<RelatedIncident> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last

) {

    public record RelatedIncident(

            UUID id,
            String ruleCode,
            String title,
            IncidentSeverity severity,
            IncidentStatus status,
            long eventCount,
            Instant windowStart,
            Instant windowEnd,
            Instant detectedAt

    ) {
    }
}
