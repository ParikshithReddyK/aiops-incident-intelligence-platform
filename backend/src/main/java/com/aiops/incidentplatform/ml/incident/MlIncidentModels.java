package com.aiops.incidentplatform.ml.incident;

import com.aiops.incidentplatform.ml.dto.MlApi;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;
import java.util.UUID;

public final class MlIncidentModels {

    private MlIncidentModels() {
    }

    public enum WriteOutcome {

        CREATED,

        DUPLICATE,

        NOT_FLAGGED
    }

    public record WriteResult(
            WriteOutcome outcome,
            UUID incidentId
    ) {
    }

    public record EvidenceResponse(
            UUID incidentId,

            String algorithm,

            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant recordedAt,

            MlApi.AnomalyDetectionResponse assessment
    ) {
    }

    public record RunSummary(
            Instant windowStart,
            Instant windowEnd,
            int created,
            int duplicates,
            int notFlagged,
            int skipped,
            int limited,
            int failed,
            boolean serviceLimitExceeded
    ) {
    }
}
