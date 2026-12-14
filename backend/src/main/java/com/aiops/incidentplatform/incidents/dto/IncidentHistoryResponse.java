
package com.aiops.incidentplatform.incidents.dto;

import com.aiops.incidentplatform.incidents.model.IncidentAction;
import com.aiops.incidentplatform.incidents.model.IncidentStatus;

import java.time.Instant;
import java.util.UUID;

public record IncidentHistoryResponse(

        Long id,
        UUID incidentId,
        IncidentAction action,
        IncidentStatus previousStatus,
        IncidentStatus newStatus,
        Instant transitionedAt

) {
}
