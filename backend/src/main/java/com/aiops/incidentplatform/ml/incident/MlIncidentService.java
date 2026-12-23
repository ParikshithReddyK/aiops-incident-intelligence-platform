package com.aiops.incidentplatform.ml.incident;

import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.ml.dto.MlApi;

import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
public class MlIncidentService {

    private static final String ALGORITHM =
            "statistical-zscore-v1";

    private final MlIncidentStore store;

    private final JsonMapper jsonMapper;

    public MlIncidentService(
            MlIncidentStore store,
            JsonMapper jsonMapper
    ) {

        this.store = store;

        this.jsonMapper = jsonMapper;
    }

    @Transactional(
            propagation = Propagation.REQUIRES_NEW
    )
    public MlIncidentModels.WriteResult persistIfAnomalous(
            MlApi.AnomalyDetectionResponse assessment,
            Instant detectedAt
    ) {

        Objects.requireNonNull(assessment);

        Objects.requireNonNull(detectedAt);

        if (!assessment.isAnomaly()) {

            return new MlIncidentModels.WriteResult(
                    MlIncidentModels.WriteOutcome.NOT_FLAGGED,
                    null
            );
        }

        MlApi.FeatureVector current =
                assessment.current();

        List<String> flaggedMetrics =
                assessment.assessments()

                        .stream()

                        .filter(
                                metric ->
                                        metric.status()
                                        == MlApi.MetricStatus.ANOMALOUS
                        )

                        .map(
                                MlApi.MetricAssessment::metric
                        )

                        .sorted()

                        .toList();

        validateAssessment(
                assessment,
                flaggedMetrics,
                detectedAt
        );

        IncidentSeverity severity =
                determineSeverity(
                        current,
                        flaggedMetrics
                );

        UUID incidentId =
                UUID.randomUUID();

        String title =
                "Statistical anomaly detected in "
                + assessment.serviceName();

        String description =
                "Anomalous metrics: "
                + String.join(", ", flaggedMetrics)

                + ". Observation contains "
                + current.totalLogs()
                + " logs, including "
                + current.errorCount()
                + " errors and "
                + current.warningCount()
                + " warnings.";

        String assessmentJson =
                jsonMapper.writeValueAsString(
                        assessment
                );

        int inserted = store.insertAnomaly(

                incidentId,

                assessment.serviceName(),

                title,

                description,

                severity,

                current.totalLogs(),

                current.windowStart(),

                current.windowEnd(),

                detectedAt.truncatedTo(
                        ChronoUnit.MICROS
                ),

                ALGORITHM,

                assessmentJson
        );

        if (inserted == 0) {

            return new MlIncidentModels.WriteResult(
                    MlIncidentModels.WriteOutcome.DUPLICATE,
                    null
            );
        }

        if (inserted != 1) {

            throw new IllegalStateException(
                    "Unexpected ML incident insertion count"
            );
        }

        return new MlIncidentModels.WriteResult(
                MlIncidentModels.WriteOutcome.CREATED,
                incidentId
        );
    }

    private void validateAssessment(
            MlApi.AnomalyDetectionResponse assessment,
            List<String> flaggedMetrics,
            Instant detectedAt
    ) {

        MlApi.FeatureVector current =
                assessment.current();

        if (
                assessment.status()
                != MlApi.AssessmentStatus.ANOMALY_DETECTED

                || flaggedMetrics.isEmpty()
        ) {

            throw new IllegalArgumentException(
                    "Anomaly assessment is inconsistent"
            );
        }

        if (
                !assessment.serviceName()
                        .equals(
                                current.serviceName()
                        )

                || current.totalLogs() <= 0

                || !current.windowStart()
                        .isBefore(
                                current.windowEnd()
                        )

                || detectedAt.isBefore(
                        current.windowEnd()
                )
        ) {

            throw new IllegalArgumentException(
                    "Invalid current observation window"
            );
        }
    }

    private IncidentSeverity determineSeverity(
            MlApi.FeatureVector current,
            List<String> flaggedMetrics
    ) {

        boolean errorRateAnomaly =
                flaggedMetrics.contains(
                        "errorRate"
                );

        if (
                errorRateAnomaly

                && current.errorRate() >= 0.5

                && current.errorCount() >= 10
        ) {

            return IncidentSeverity.CRITICAL;
        }

        if (errorRateAnomaly) {

            return IncidentSeverity.HIGH;
        }

        return IncidentSeverity.MEDIUM;
    }

    @Transactional(readOnly = true)
    public Optional<MlIncidentModels.EvidenceResponse> findEvidence(
            UUID incidentId
    ) {

        return store.findEvidence(
                        incidentId
                )

                .map(row -> {

                    MlApi.AnomalyDetectionResponse assessment =
                            jsonMapper.readValue(
                                    row.assessmentJson(),
                                    MlApi.AnomalyDetectionResponse.class
                            );

                    return new MlIncidentModels.EvidenceResponse(
                            row.incidentId(),
                            row.algorithm(),
                            row.recordedAt(),
                            assessment
                    );
                });
    }
}
