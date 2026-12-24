package com.aiops.incidentplatform.ml.incident;

import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.ml.analysis.MlAnalysisModels;
import com.aiops.incidentplatform.ml.analysis.MlHybridModels;
import com.aiops.incidentplatform.ml.config.MlHybridProperties;
import com.aiops.incidentplatform.ml.dto.MlApi;
import com.aiops.incidentplatform.ml.dto.MlModelApi;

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

    private static final String HYBRID_ALGORITHM =
            "hybrid-anomaly-assessment-v1";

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
            return notFlagged();
        }

        MlApi.FeatureVector current =
                assessment.current();

        List<String> flaggedMetrics =
                flaggedMetrics(assessment);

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

        UUID incidentId = UUID.randomUUID();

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

        return writeResult(
                inserted,
                incidentId
        );
    }

    @Transactional(
            propagation = Propagation.REQUIRES_NEW
    )
    public MlIncidentModels.WriteResult persistHybridIfAnomalous(
            MlAnalysisModels.ServiceResult result,
            Instant detectedAt
    ) {

        Objects.requireNonNull(result);
        Objects.requireNonNull(detectedAt);

        MlHybridModels.Assessment hybrid =
                Objects.requireNonNull(
                        result.hybridAssessment(),
                        "Hybrid assessment is required"
                );

        if (!hybrid.isAnomaly()) {
            return notFlagged();
        }

        validateHybridAssessment(
                result,
                hybrid
        );

        MlApi.FeatureVector current =
                hybrid.current();

        validateObservation(
                result.serviceName(),
                current,
                detectedAt
        );

        MlApi.AnomalyDetectionResponse statistical =
                result.assessment();

        boolean statisticalAnomaly =
                statistical != null
                && statistical.isAnomaly();

        List<String> metrics =
                statisticalAnomaly
                        ? flaggedMetrics(statistical)
                        : List.of();

        if (statisticalAnomaly) {

            validateAssessment(
                    statistical,
                    metrics,
                    detectedAt
            );
        }

        /*
         * Preserve the statistical severity policy.
         * A model-only score is not a severity probability.
         */
        IncidentSeverity severity =
                statisticalAnomaly
                        ? determineSeverity(
                                current,
                                metrics
                        )
                        : IncidentSeverity.MEDIUM;

        String title = switch (hybrid.trigger()) {

            case STATISTICAL ->
                    "Statistical anomaly detected in "
                    + current.serviceName();

            case MODEL ->
                    "Machine learning anomaly detected in "
                    + current.serviceName();

            case BOTH ->
                    "Hybrid anomaly detected in "
                    + current.serviceName();

            case NONE ->
                    throw new IllegalArgumentException(
                            "Anomaly trigger is required"
                    );
        };

        String description =
                buildHybridDescription(
                        hybrid,
                        metrics
                );

        MlIncidentModels.HybridEvidencePayload evidence =
                new MlIncidentModels.HybridEvidencePayload(
                        "1.0",
                        hybrid.mode(),
                        current,
                        result.outcome(),
                        hybrid.statisticalStatus(),
                        result.httpStatus(),
                        statistical,
                        hybrid.model(),
                        hybrid.decision(),
                        hybrid.trigger()
                );

        String evidenceJson =
                jsonMapper.writeValueAsString(
                        evidence
                );

        UUID incidentId = UUID.randomUUID();

        Instant recordedAt =
                detectedAt.truncatedTo(
                        ChronoUnit.MICROS
                );

        int inserted = store.insertHybridAnomaly(
                incidentId,
                current.serviceName(),
                title,
                description,
                severity,
                current.totalLogs(),
                current.windowStart(),
                current.windowEnd(),
                recordedAt,
                HYBRID_ALGORITHM,
                evidenceJson
        );

        MlIncidentModels.WriteResult writeResult =
                writeResult(
                        inserted,
                        incidentId
                );

        if (
                writeResult.outcome()
                != MlIncidentModels.WriteOutcome.CREATED
        ) {
            return writeResult;
        }

        /*
         * Preserve the old evidence API whenever the
         * statistical detector independently found an anomaly.
         *
         * This insert participates in the same transaction.
         */
        if (statisticalAnomaly) {

            int evidenceInserted =
                    store.insertStatisticalEvidence(
                            incidentId,
                            ALGORITHM,
                            jsonMapper.writeValueAsString(
                                    statistical
                            ),
                            recordedAt
                    );

            if (evidenceInserted != 1) {

                throw new IllegalStateException(
                        "Unexpected statistical evidence insertion count"
                );
            }
        }

        return writeResult;
    }

    private void validateHybridAssessment(
            MlAnalysisModels.ServiceResult result,
            MlHybridModels.Assessment hybrid
    ) {

        if (
                hybrid.mode()
                == MlHybridProperties.Mode.STATISTICAL_ONLY
        ) {

            throw new IllegalArgumentException(
                    "Hybrid evidence requires shadow or hybrid mode"
            );
        }

        MlApi.AnomalyDetectionResponse statistical =
                result.assessment();

        boolean statisticalAnomaly =
                statistical != null
                && statistical.isAnomaly();

        if (
                statisticalAnomaly
                != (
                    hybrid.statisticalStatus()
                    == MlHybridModels.DetectorStatus.ANOMALOUS
                )
        ) {

            throw new IllegalArgumentException(
                    "Statistical anomaly status mismatch"
            );
        }

        MlModelApi.PredictionResponse prediction =
                hybrid.model().prediction();

        if (prediction != null) {

            MlApi.FeatureVector current =
                    hybrid.current();

            if (

                    !current.serviceName()
                            .equals(prediction.serviceName())

                    || !current.windowStart()
                            .equals(prediction.windowStart())

                    || !current.windowEnd()
                            .equals(prediction.windowEnd())
            ) {

                throw new IllegalArgumentException(
                        "Model prediction observation mismatch"
                );
            }
        }

        boolean modelAnomaly =
                hybrid.mode()
                        == MlHybridProperties.Mode.HYBRID

                && hybrid.model().status()
                        == MlHybridModels.DetectorStatus.ANOMALOUS;

        MlHybridModels.Trigger expectedTrigger;

        if (statisticalAnomaly && modelAnomaly) {

            expectedTrigger =
                    MlHybridModels.Trigger.BOTH;

        } else if (statisticalAnomaly) {

            expectedTrigger =
                    MlHybridModels.Trigger.STATISTICAL;

        } else if (modelAnomaly) {

            expectedTrigger =
                    MlHybridModels.Trigger.MODEL;

        } else {

            expectedTrigger =
                    MlHybridModels.Trigger.NONE;
        }

        if (
                expectedTrigger == MlHybridModels.Trigger.NONE
                || hybrid.trigger() != expectedTrigger
        ) {

            throw new IllegalArgumentException(
                    "Hybrid anomaly trigger is inconsistent"
            );
        }
    }

    private String buildHybridDescription(
            MlHybridModels.Assessment hybrid,
            List<String> metrics
    ) {

        MlApi.FeatureVector current =
                hybrid.current();

        StringBuilder description =
                new StringBuilder();

        description
                .append("Detection mode: ")
                .append(hybrid.mode())
                .append(". Trigger: ")
                .append(hybrid.trigger())
                .append(". Statistical detector: ")
                .append(hybrid.statisticalStatus())
                .append(". Model detector: ")
                .append(hybrid.model().status())
                .append(".");

        if (!metrics.isEmpty()) {

            description
                    .append(" Anomalous statistical metrics: ")
                    .append(String.join(", ", metrics))
                    .append(".");
        }

        MlModelApi.PredictionResponse prediction =
                hybrid.model().prediction();

        if (prediction != null) {

            description
                    .append(" Model version: ")
                    .append(prediction.modelVersion())
                    .append(". Anomaly score: ")
                    .append(prediction.anomalyScore())
                    .append(". Threshold: ")
                    .append(prediction.threshold())
                    .append(".");

            if (
                    hybrid.mode()
                    == MlHybridProperties.Mode.SHADOW
            ) {

                description.append(
                        " Model prediction is observational."
                );
            }
        }

        description
                .append(" Observation contains ")
                .append(current.totalLogs())
                .append(" logs, including ")
                .append(current.errorCount())
                .append(" errors and ")
                .append(current.warningCount())
                .append(" warnings.");

        return description.toString();
    }

    private List<String> flaggedMetrics(
            MlApi.AnomalyDetectionResponse assessment
    ) {

        return assessment.assessments()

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
    }

    private void validateAssessment(
            MlApi.AnomalyDetectionResponse assessment,
            List<String> flaggedMetrics,
            Instant detectedAt
    ) {

        if (

                assessment.status()
                        != MlApi.AssessmentStatus.ANOMALY_DETECTED

                || flaggedMetrics.isEmpty()
        ) {

            throw new IllegalArgumentException(
                    "Anomaly assessment is inconsistent"
            );
        }

        validateObservation(
                assessment.serviceName(),
                assessment.current(),
                detectedAt
        );
    }

    private void validateObservation(
            String serviceName,
            MlApi.FeatureVector current,
            Instant detectedAt
    ) {

        if (

                !serviceName.equals(
                        current.serviceName()
                )

                || current.totalLogs() <= 0

                || !current.windowStart().isBefore(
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

    private MlIncidentModels.WriteResult notFlagged() {

        return new MlIncidentModels.WriteResult(
                MlIncidentModels.WriteOutcome.NOT_FLAGGED,
                null
        );
    }

    private MlIncidentModels.WriteResult writeResult(
            int inserted,
            UUID incidentId
    ) {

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

    @Transactional(readOnly = true)
    public Optional<MlIncidentModels.HybridEvidenceResponse> findHybridEvidence(
            UUID incidentId
    ) {

        return store.findHybridEvidence(
                        incidentId
                )

                .map(row -> {

                    MlIncidentModels.HybridEvidencePayload evidence =
                            jsonMapper.readValue(
                                    row.assessmentJson(),
                                    MlIncidentModels.HybridEvidencePayload.class
                            );

                    return new MlIncidentModels.HybridEvidenceResponse(
                            row.incidentId(),
                            row.algorithm(),
                            row.recordedAt(),
                            evidence
                    );
                });
    }
}
