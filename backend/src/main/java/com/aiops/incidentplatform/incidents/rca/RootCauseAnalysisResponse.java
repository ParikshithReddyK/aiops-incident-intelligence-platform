package com.aiops.incidentplatform.incidents.rca;

import com.aiops.incidentplatform.incidents.correlation.IncidentCorrelationResponse;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;
import java.util.UUID;

public record RootCauseAnalysisResponse(

        UUID incidentId,

        String serviceName,

        @JsonFormat(shape = JsonFormat.Shape.STRING)
        Instant windowStart,

        @JsonFormat(shape = JsonFormat.Shape.STRING)
        Instant windowEnd,

        AnalysisScope scope,

        LogCollectionStatus logCollectionStatus,

        int collectedLogCount,

        int maximumLogSignals,

        IncidentCorrelationResponse correlation,

        RootCauseModels.AnalysisResult analysis

) {

    public enum AnalysisScope {

        TARGET_SERVICE_INCIDENT_WINDOW
    }

    public enum LogCollectionStatus {

        COMPLETE,

        LIMIT_EXCEEDED
    }
}
