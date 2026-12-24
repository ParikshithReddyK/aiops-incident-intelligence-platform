package com.aiops.incidentplatform.ml.analysis;

import com.aiops.incidentplatform.ml.client.MlServiceClient;
import com.aiops.incidentplatform.ml.config.MlHybridProperties;
import com.aiops.incidentplatform.ml.dto.MlApi;
import com.aiops.incidentplatform.ml.dto.MlModelApi;
import com.aiops.incidentplatform.ml.exception.MlServiceException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Objects;

import static com.aiops.incidentplatform.ml.analysis.MlHybridModels.*;

@Service
public class MlHybridAssessmentService {

    private static final Logger log =
            LoggerFactory.getLogger(
                    MlHybridAssessmentService.class
            );

    private static final Duration MODEL_WINDOW =
            Duration.ofMinutes(5);

    private static final int MINIMUM_LOGS = 10;

    private static final int MAXIMUM_LOGS = 5000;

    private final MlServiceClient mlServiceClient;

    private final MlHybridProperties properties;

    public MlHybridAssessmentService(
            MlServiceClient mlServiceClient,
            MlHybridProperties properties
    ) {

        this.mlServiceClient =
                Objects.requireNonNull(mlServiceClient);

        this.properties =
                Objects.requireNonNull(properties);
    }

    public MlHybridProperties.Mode mode() {
        return properties.mode();
    }

    public Assessment assess(
            MlApi.FeatureVector current,
            MlAnalysisModels.ServiceResult statistical
    ) {

        Objects.requireNonNull(current);
        Objects.requireNonNull(statistical);

        if (
                !current.serviceName().equals(
                        statistical.serviceName()
                )
        ) {
            throw new IllegalArgumentException(
                    "Assessment service name mismatch"
            );
        }

        if (
                statistical.assessment() != null
                && !current.equals(
                        statistical.assessment().current()
                )
        ) {
            throw new IllegalArgumentException(
                    "Assessment feature vector mismatch"
            );
        }

        DetectorStatus statisticalStatus =
                statisticalStatus(statistical);

        ModelAssessment model =
                assessModel(current);

        boolean statisticalAnomaly =
                statisticalStatus
                        == DetectorStatus.ANOMALOUS;

        boolean modelAnomaly =
                model.status()
                        == DetectorStatus.ANOMALOUS;

        if (mode() != MlHybridProperties.Mode.HYBRID) {

            if (statisticalAnomaly) {
                return result(
                        current,
                        statisticalStatus,
                        model,
                        Decision.ANOMALY_DETECTED,
                        Trigger.STATISTICAL
                );
            }

            Decision decision =
                    statisticalStatus == DetectorStatus.NORMAL
                            ? Decision.NO_ANOMALY_DETECTED
                            : Decision.INCONCLUSIVE;

            return result(
                    current,
                    statisticalStatus,
                    model,
                    decision,
                    Trigger.NONE
            );
        }

        if (statisticalAnomaly && modelAnomaly) {

            return result(
                    current,
                    statisticalStatus,
                    model,
                    Decision.ANOMALY_DETECTED,
                    Trigger.BOTH
            );
        }

        if (statisticalAnomaly) {

            return result(
                    current,
                    statisticalStatus,
                    model,
                    Decision.ANOMALY_DETECTED,
                    Trigger.STATISTICAL
            );
        }

        if (modelAnomaly) {

            return result(
                    current,
                    statisticalStatus,
                    model,
                    Decision.ANOMALY_DETECTED,
                    Trigger.MODEL
            );
        }

        boolean bothNormal =
                statisticalStatus == DetectorStatus.NORMAL
                && model.status() == DetectorStatus.NORMAL;

        return result(
                current,
                statisticalStatus,
                model,
                bothNormal
                        ? Decision.NO_ANOMALY_DETECTED
                        : Decision.INCONCLUSIVE,
                Trigger.NONE
        );
    }

    private Assessment result(
            MlApi.FeatureVector current,
            DetectorStatus statisticalStatus,
            ModelAssessment model,
            Decision decision,
            Trigger trigger
    ) {

        return new Assessment(
                mode(),
                current,
                statisticalStatus,
                model,
                decision,
                trigger
        );
    }

    private ModelAssessment assessModel(
            MlApi.FeatureVector current
    ) {

        if (
                mode()
                == MlHybridProperties.Mode.STATISTICAL_ONLY
        ) {
            return ModelAssessment.skipped(
                    DetectorStatus.DISABLED
            );
        }

        if (!isModelEligible(current)) {

            return ModelAssessment.skipped(
                    DetectorStatus.INELIGIBLE
            );
        }

        try {

            MlModelApi.PredictionResponse prediction =
                    mlServiceClient.predictAnomaly(
                            current
                    );

            return ModelAssessment.predicted(
                    prediction
            );

        } catch (MlServiceException exception) {

            return switch (
                    exception.getFailureType()
            ) {

                case HTTP_ERROR ->
                        ModelAssessment.httpError(
                                exception.getHttpStatus()
                        );

                case UNAVAILABLE ->
                        ModelAssessment.skipped(
                                DetectorStatus.UNAVAILABLE
                        );

                case PROTOCOL_ERROR ->
                        ModelAssessment.skipped(
                                DetectorStatus.PROTOCOL_ERROR
                        );
            };

        } catch (RuntimeException exception) {

            log.warn(
                    "Trained model assessment failed: {}",
                    exception.getClass().getSimpleName()
            );

            return ModelAssessment.skipped(
                    DetectorStatus.FAILED
            );
        }
    }

    private boolean isModelEligible(
            MlApi.FeatureVector current
    ) {

        Duration actualDuration = Duration.between(
                current.windowStart(),
                current.windowEnd()
        );

        return MODEL_WINDOW.equals(actualDuration)

                && Double.compare(
                        current.durationSeconds(),
                        300.0
                ) == 0

                && current.totalLogs() >= MINIMUM_LOGS

                && current.totalLogs() <= MAXIMUM_LOGS;
    }

    private DetectorStatus statisticalStatus(
            MlAnalysisModels.ServiceResult result
    ) {

        return switch (result.outcome()) {

            case ASSESSED -> switch (
                    result.assessment().status()
            ) {

                case ANOMALY_DETECTED ->
                        DetectorStatus.ANOMALOUS;

                case NO_ANOMALY_DETECTED ->
                        DetectorStatus.NORMAL;

                case INSUFFICIENT_DATA ->
                        DetectorStatus.INSUFFICIENT_DATA;
            };

            case NO_CURRENT_LOGS,
                 INSUFFICIENT_HISTORY ->
                    DetectorStatus.INSUFFICIENT_DATA;

            case WINDOW_LIMIT_EXCEEDED,
                 ANALYSIS_LIMIT_EXCEEDED ->
                    DetectorStatus.INELIGIBLE;

            case ML_HTTP_ERROR ->
                    DetectorStatus.HTTP_ERROR;

            case ML_UNAVAILABLE ->
                    DetectorStatus.UNAVAILABLE;

            case ML_PROTOCOL_ERROR ->
                    DetectorStatus.PROTOCOL_ERROR;

            case ANALYSIS_FAILED ->
                    DetectorStatus.FAILED;
        };
    }
}
