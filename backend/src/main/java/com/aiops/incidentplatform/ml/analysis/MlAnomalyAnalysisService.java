package com.aiops.incidentplatform.ml.analysis;

import com.aiops.incidentplatform.ml.client.MlServiceClient;
import com.aiops.incidentplatform.ml.config.MlAnalysisProperties;
import com.aiops.incidentplatform.ml.config.MlHybridProperties;
import com.aiops.incidentplatform.ml.dto.MlApi;
import com.aiops.incidentplatform.ml.exception.MlCollectionLimitException;
import com.aiops.incidentplatform.ml.exception.MlServiceException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class MlAnomalyAnalysisService {

    private static final Logger log =
            LoggerFactory.getLogger(
                    MlAnomalyAnalysisService.class
            );

    private static final Set<String> EXPECTED_METRICS =
            Set.of(
                    "errorRate",
                    "warningRate",
                    "logsPerMinute"
            );

    private final MlHistoricalLogCollector collector;

    private final MlServiceClient mlServiceClient;

    private final MlAnalysisProperties properties;

    private final MlHybridAssessmentService hybridService;

    @Autowired
    public MlAnomalyAnalysisService(
            MlHistoricalLogCollector collector,
            MlServiceClient mlServiceClient,
            MlAnalysisProperties properties,
            MlHybridAssessmentService hybridService
    ) {

        this.collector = collector;
        this.mlServiceClient = mlServiceClient;
        this.properties = properties;
        this.hybridService =
                Objects.requireNonNull(hybridService);
    }

    /*
     * Preserve existing explicit construction
     * with statistical-only behavior.
     */
    public MlAnomalyAnalysisService(
            MlHistoricalLogCollector collector,
            MlServiceClient mlServiceClient,
            MlAnalysisProperties properties
    ) {

        this(
                collector,
                mlServiceClient,
                properties,
                new MlHybridAssessmentService(
                        mlServiceClient,
                        new MlHybridProperties(
                                MlHybridProperties.Mode.STATISTICAL_ONLY
                        )
                )
        );
    }

    /*
     * Suspend any surrounding transaction.
     * Database collection and remote HTTP requests
     * must not share the same transaction.
     */
    @Transactional(
            propagation = Propagation.NOT_SUPPORTED
    )
    public MlAnalysisModels.RunResult analyzeLastCompletedWindow(
            Instant now
    ) {

        Objects.requireNonNull(now);

        long windowSeconds =
                properties.windowDuration()
                        .getSeconds();

        long windowEndSeconds =
                Math.floorDiv(
                        now.getEpochSecond(),
                        windowSeconds
                ) * windowSeconds;

        Instant windowEnd =
                Instant.ofEpochSecond(
                        windowEndSeconds
                );

        Instant windowStart =
                windowEnd.minusSeconds(
                        windowSeconds
                );

        MlAnalysisModels.Discovery discovery =
                collector.discoverActiveServices(
                        windowStart,
                        windowEnd
                );

        if (discovery.serviceLimitExceeded()) {

            log.warn(
                    "ML analysis service limit exceeded"
            );
        }

        List<MlAnalysisModels.ServiceResult> results =
                new ArrayList<>();

        for (
                String serviceName
                : discovery.serviceNames()
        ) {

            results.add(
                    analyzeService(
                            serviceName,
                            windowEnd
                    )
            );
        }

        return new MlAnalysisModels.RunResult(
                windowStart,
                windowEnd,
                discovery.serviceLimitExceeded(),
                results
        );
    }

    /**
     * Replay exactly one service in an already completed, aligned observation
     * window. Collection and HTTP inference retain their existing boundaries.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public MlAnalysisModels.ServiceResult analyzeCompletedServiceWindow(
            String serviceName,
            Instant windowEnd
    ) {
        Objects.requireNonNull(serviceName);
        Objects.requireNonNull(windowEnd);
        long seconds = properties.windowDuration().getSeconds();
        if (serviceName.isBlank()
                || windowEnd.getNano() != 0
                || Math.floorMod(windowEnd.getEpochSecond(), seconds) != 0
                || windowEnd.isAfter(Instant.now())) {
            throw new IllegalArgumentException(
                    "A service and completed aligned window are required"
            );
        }
        return analyzeService(serviceName, windowEnd);
    }

    private MlAnalysisModels.ServiceResult analyzeService(
            String serviceName,
            Instant windowEnd
    ) {

        try {

            MlAnalysisModels.WindowSnapshot snapshot =
                    collector.collect(
                            serviceName,
                            windowEnd
                    );

            if (
                    snapshot.current()
                            .logs()
                            .isEmpty()
            ) {

                return MlAnalysisModels.ServiceResult.skipped(
                        serviceName,
                        MlAnalysisModels.Outcome.NO_CURRENT_LOGS
                );
            }

            /*
             * Preserve legacy behavior and remote call
             * ordering when trained-model inference is disabled.
             */
            if (
                    hybridService.mode()
                    == MlHybridProperties.Mode.STATISTICAL_ONLY
            ) {

                return assessStatistical(
                        serviceName,
                        snapshot,
                        null
                );
            }

            /*
             * In shadow and hybrid modes, extract current
             * features before assessing historical data.
             */
            MlApi.FeatureVector current =
                    extractValidatedFeatures(
                            snapshot.current()
                    );

            MlAnalysisModels.ServiceResult statistical;

            try {

                statistical = assessStatistical(
                        serviceName,
                        snapshot,
                        current
                );

            } catch (MlServiceException exception) {

                statistical = mapMlFailure(
                        serviceName,
                        exception
                );

            } catch (RuntimeException exception) {

                statistical = mapAnalysisFailure(
                        serviceName,
                        exception
                );
            }

            /*
             * Statistical failure does not prevent a
             * trained-model prediction.
             */
            MlHybridModels.Assessment hybrid =
                    hybridService.assess(
                            current,
                            statistical
                    );

            return statistical.withHybridAssessment(
                    hybrid
            );

        } catch (MlCollectionLimitException exception) {

            MlAnalysisModels.Outcome outcome =
                    exception.getLimitType()
                            == MlCollectionLimitException.LimitType.WINDOW

                            ? MlAnalysisModels.Outcome.WINDOW_LIMIT_EXCEEDED

                            : MlAnalysisModels.Outcome.ANALYSIS_LIMIT_EXCEEDED;

            return MlAnalysisModels.ServiceResult.skipped(
                    serviceName,
                    outcome
            );

        } catch (MlServiceException exception) {

            return mapMlFailure(
                    serviceName,
                    exception
            );

        } catch (RuntimeException exception) {

            return mapAnalysisFailure(
                    serviceName,
                    exception
            );
        }
    }

    private MlAnalysisModels.ServiceResult assessStatistical(
            String serviceName,
            MlAnalysisModels.WindowSnapshot snapshot,
            MlApi.FeatureVector extractedCurrent
    ) {

        boolean noHistoricalLogs =
                snapshot.baseline()

                        .stream()

                        .allMatch(
                                request ->
                                        request.logs().isEmpty()
                        );

        if (noHistoricalLogs) {

            return MlAnalysisModels.ServiceResult.skipped(
                    serviceName,
                    MlAnalysisModels.Outcome.INSUFFICIENT_HISTORY
            );
        }

        List<MlApi.FeatureVector> baseline =
                new ArrayList<>();

        for (
                MlApi.FeatureExtractionRequest request
                : snapshot.baseline()
        ) {

            baseline.add(
                    extractValidatedFeatures(
                            request
                    )
            );
        }

        MlApi.FeatureVector current =
                extractedCurrent != null

                        ? extractedCurrent

                        : extractValidatedFeatures(
                                snapshot.current()
                        );

        MlApi.AnomalyDetectionRequest request =
                new MlApi.AnomalyDetectionRequest(
                        baseline,
                        current
                );

        MlApi.AnomalyDetectionResponse response =
                mlServiceClient.detectAnomalies(
                        request
                );

        validateAssessment(
                current,
                response
        );

        return MlAnalysisModels.ServiceResult.assessed(
                serviceName,
                response
        );
    }

    private MlAnalysisModels.ServiceResult mapMlFailure(
            String serviceName,
            MlServiceException exception
    ) {

        return switch (
                exception.getFailureType()
        ) {

            case HTTP_ERROR ->
                    MlAnalysisModels.ServiceResult.httpError(
                            serviceName,
                            exception.getHttpStatus()
                    );

            case UNAVAILABLE ->
                    MlAnalysisModels.ServiceResult.skipped(
                            serviceName,
                            MlAnalysisModels.Outcome.ML_UNAVAILABLE
                    );

            case PROTOCOL_ERROR ->
                    MlAnalysisModels.ServiceResult.skipped(
                            serviceName,
                            MlAnalysisModels.Outcome.ML_PROTOCOL_ERROR
                    );
        };
    }

    private MlAnalysisModels.ServiceResult mapAnalysisFailure(
            String serviceName,
            RuntimeException exception
    ) {

        /*
         * Keep failures isolated without logging
         * potentially sensitive log payloads.
         */
        log.warn(
                "ML service analysis failed: {}",
                exception.getClass()
                        .getSimpleName()
        );

        return MlAnalysisModels.ServiceResult.skipped(
                serviceName,
                MlAnalysisModels.Outcome.ANALYSIS_FAILED
        );
    }

    private MlApi.FeatureVector extractValidatedFeatures(
            MlApi.FeatureExtractionRequest request
    ) {

        MlApi.FeatureVector features =
                mlServiceClient.extractFeatures(
                        request
                );

        if (

                !request.serviceName()
                        .equals(features.serviceName())

                || !request.windowStart()
                        .equals(features.windowStart())

                || !request.windowEnd()
                        .equals(features.windowEnd())

                || features.totalLogs()
                        != request.logs().size()
        ) {

            throw MlServiceException.protocolError();
        }

        return features;
    }

    private void validateAssessment(
            MlApi.FeatureVector current,
            MlApi.AnomalyDetectionResponse response
    ) {

        if (

                !current.serviceName()
                        .equals(response.serviceName())

                || !current.equals(
                        response.current()
                )
        ) {

            throw MlServiceException.protocolError();
        }

        Set<String> metricNames =
                response.assessments()

                        .stream()

                        .map(
                                MlApi.MetricAssessment::metric
                        )

                        .collect(
                                Collectors.toSet()
                        );

        if (

                !metricNames.equals(EXPECTED_METRICS)

                || response.assessments().size()
                        != EXPECTED_METRICS.size()
        ) {

            throw MlServiceException.protocolError();
        }

        boolean anyAnomaly =
                response.assessments()

                        .stream()

                        .anyMatch(
                                metric ->
                                        metric.status()
                                        == MlApi.MetricStatus.ANOMALOUS
                        );

        boolean complete =
                response.assessments()

                        .stream()

                        .noneMatch(
                                metric ->
                                        metric.status()
                                        == MlApi.MetricStatus.INSUFFICIENT_DATA
                        );

        MlApi.AssessmentStatus expectedStatus;

        if (anyAnomaly) {

            expectedStatus =
                    MlApi.AssessmentStatus.ANOMALY_DETECTED;

        } else if (!complete) {

            expectedStatus =
                    MlApi.AssessmentStatus.INSUFFICIENT_DATA;

        } else {

            expectedStatus =
                    MlApi.AssessmentStatus.NO_ANOMALY_DETECTED;
        }

        if (

                response.isAnomaly() != anyAnomaly

                || response.assessmentComplete() != complete

                || response.status() != expectedStatus
        ) {

            throw MlServiceException.protocolError();
        }
    }
}
