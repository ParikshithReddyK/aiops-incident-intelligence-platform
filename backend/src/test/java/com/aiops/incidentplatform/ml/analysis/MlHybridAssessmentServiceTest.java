package com.aiops.incidentplatform.ml.analysis;

import com.aiops.incidentplatform.ml.client.MlServiceClient;
import com.aiops.incidentplatform.ml.config.MlAnalysisProperties;
import com.aiops.incidentplatform.ml.config.MlHybridProperties;
import com.aiops.incidentplatform.ml.dto.MlApi;
import com.aiops.incidentplatform.ml.dto.MlModelApi;
import com.aiops.incidentplatform.ml.exception.MlServiceException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static com.aiops.incidentplatform.ml.analysis.MlHybridModels.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MlHybridAssessmentServiceTest {

    private static final String SERVICE =
            "payment-service";

    private static final Instant START =
            Instant.parse("2026-12-22T10:00:00Z");

    private static final Instant END =
            START.plusSeconds(300);

    private MlServiceClient client;

    private MlHistoricalLogCollector collector;

    private MlApi.FeatureVector current;

    @BeforeEach
    void setUp() {

        client = mock(MlServiceClient.class);

        collector = mock(
                MlHistoricalLogCollector.class
        );

        current = vector(
                START,
                20,
                10,
                300
        );
    }

    @Test
    void shouldDisableModelInStatisticalOnlyMode() {

        Assessment result = engine(
                MlHybridProperties.Mode.STATISTICAL_ONLY
        ).assess(
                current,
                statistical(false)
        );

        assertEquals(
                DetectorStatus.DISABLED,
                result.model().status()
        );

        assertEquals(
                Decision.NO_ANOMALY_DETECTED,
                result.decision()
        );

        verify(
                client,
                never()
        ).predictAnomaly(any());
    }

    @Test
    void shouldIgnoreModelAnomalyInShadowMode() {

        when(
                client.predictAnomaly(current)
        ).thenReturn(
                prediction(current, true)
        );

        Assessment result = engine(
                MlHybridProperties.Mode.SHADOW
        ).assess(
                current,
                statistical(false)
        );

        assertEquals(
                DetectorStatus.ANOMALOUS,
                result.model().status()
        );

        assertEquals(
                Decision.NO_ANOMALY_DETECTED,
                result.decision()
        );

        assertEquals(
                Trigger.NONE,
                result.trigger()
        );

        assertFalse(result.isAnomaly());
    }

    @Test
    void shouldFlagBothDetectorsInHybridMode() {

        when(
                client.predictAnomaly(current)
        ).thenReturn(
                prediction(current, true)
        );

        Assessment result = engine(
                MlHybridProperties.Mode.HYBRID
        ).assess(
                current,
                statistical(true)
        );

        assertTrue(result.isAnomaly());

        assertEquals(
                Trigger.BOTH,
                result.trigger()
        );
    }

    @Test
    void shouldFlagModelOnlyAnomaly() {

        when(
                client.predictAnomaly(current)
        ).thenReturn(
                prediction(current, true)
        );

        Assessment result = engine(
                MlHybridProperties.Mode.HYBRID
        ).assess(
                current,
                statistical(false)
        );

        assertTrue(result.isAnomaly());

        assertEquals(
                Trigger.MODEL,
                result.trigger()
        );
    }

    @Test
    void shouldFlagStatisticalOnlyAnomaly() {

        when(
                client.predictAnomaly(current)
        ).thenReturn(
                prediction(current, false)
        );

        Assessment result = engine(
                MlHybridProperties.Mode.HYBRID
        ).assess(
                current,
                statistical(true)
        );

        assertTrue(result.isAnomaly());

        assertEquals(
                Trigger.STATISTICAL,
                result.trigger()
        );
    }

    @Test
    void shouldReturnNormalWhenBothDetectorsAreNormal() {

        when(
                client.predictAnomaly(current)
        ).thenReturn(
                prediction(current, false)
        );

        Assessment result = engine(
                MlHybridProperties.Mode.HYBRID
        ).assess(
                current,
                statistical(false)
        );

        assertTrue(result.isConclusive());

        assertFalse(result.isAnomaly());

        assertEquals(
                Decision.NO_ANOMALY_DETECTED,
                result.decision()
        );
    }

    @Test
    void shouldPreserveStatisticalAnomalyWhenModelFails() {

        when(
                client.predictAnomaly(current)
        ).thenThrow(
                MlServiceException.unavailable()
        );

        Assessment result = engine(
                MlHybridProperties.Mode.HYBRID
        ).assess(
                current,
                statistical(true)
        );

        assertTrue(result.isAnomaly());

        assertEquals(
                Trigger.STATISTICAL,
                result.trigger()
        );

        assertEquals(
                DetectorStatus.UNAVAILABLE,
                result.model().status()
        );

        assertNull(
                result.model().prediction()
        );
    }

    @Test
    void shouldReturnInconclusiveWhenModelUnavailable() {

        when(
                client.predictAnomaly(current)
        ).thenThrow(
                MlServiceException.unavailable()
        );

        Assessment result = engine(
                MlHybridProperties.Mode.HYBRID
        ).assess(
                current,
                statistical(false)
        );

        assertFalse(result.isConclusive());

        assertEquals(
                Decision.INCONCLUSIVE,
                result.decision()
        );
    }

    @Test
    void shouldReturnInconclusiveWithoutStatisticalHistory() {

        when(
                client.predictAnomaly(current)
        ).thenReturn(
                prediction(current, false)
        );

        Assessment result = engine(
                MlHybridProperties.Mode.HYBRID
        ).assess(
                current,
                MlAnalysisModels.ServiceResult.skipped(
                        SERVICE,
                        MlAnalysisModels.Outcome.INSUFFICIENT_HISTORY
                )
        );

        assertEquals(
                DetectorStatus.INSUFFICIENT_DATA,
                result.statisticalStatus()
        );

        assertEquals(
                Decision.INCONCLUSIVE,
                result.decision()
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {422, 503})
    void shouldRecordModelHttpFailure(
            int status
    ) {

        when(
                client.predictAnomaly(current)
        ).thenThrow(
                MlServiceException.httpError(status)
        );

        Assessment result = engine(
                MlHybridProperties.Mode.HYBRID
        ).assess(
                current,
                statistical(false)
        );

        assertEquals(
                DetectorStatus.HTTP_ERROR,
                result.model().status()
        );

        assertEquals(
                status,
                result.model().httpStatus()
        );

        assertEquals(
                Decision.INCONCLUSIVE,
                result.decision()
        );
    }

    @Test
    void shouldRejectIneligibleLogCount() {

        MlApi.FeatureVector insufficient = vector(
                START,
                5,
                1,
                300
        );

        Assessment result = engine(
                MlHybridProperties.Mode.HYBRID
        ).assess(
                insufficient,
                MlAnalysisModels.ServiceResult.skipped(
                        SERVICE,
                        MlAnalysisModels.Outcome.INSUFFICIENT_HISTORY
                )
        );

        assertEquals(
                DetectorStatus.INELIGIBLE,
                result.model().status()
        );

        verify(
                client,
                never()
        ).predictAnomaly(any());
    }

    @Test
    void shouldRejectUnsupportedWindowDuration() {

        MlApi.FeatureVector invalidDuration = vector(
                START,
                20,
                10,
                60
        );

        Assessment result = engine(
                MlHybridProperties.Mode.HYBRID
        ).assess(
                invalidDuration,
                MlAnalysisModels.ServiceResult.skipped(
                        SERVICE,
                        MlAnalysisModels.Outcome.INSUFFICIENT_HISTORY
                )
        );

        assertEquals(
                DetectorStatus.INELIGIBLE,
                result.model().status()
        );

        verify(
                client,
                never()
        ).predictAnomaly(any());
    }

    @Test
    void shouldPredictWithoutHistoricalLogs() {

        prepareSnapshot(false);

        when(
                client.predictAnomaly(current)
        ).thenReturn(
                prediction(current, true)
        );

        MlAnalysisModels.ServiceResult result =
                analysisService(
                        MlHybridProperties.Mode.HYBRID
                ).analyzeLastCompletedWindow(
                        END.plusSeconds(5)
                ).results().getFirst();

        assertEquals(
                MlAnalysisModels.Outcome.INSUFFICIENT_HISTORY,
                result.outcome()
        );

        assertNull(result.assessment());

        assertNotNull(
                result.hybridAssessment()
        );

        assertEquals(
                Trigger.MODEL,
                result.hybridAssessment().trigger()
        );

        assertTrue(
                result.hybridAssessment().isAnomaly()
        );

        verify(
                client,
                never()
        ).detectAnomalies(any());

        verify(
                client,
                times(1)
        ).predictAnomaly(current);
    }

    @Test
    void shouldPredictWhenStatisticalDetectorFails() {

        prepareSnapshot(true);

        when(
                client.detectAnomalies(any())
        ).thenThrow(
                MlServiceException.unavailable()
        );

        when(
                client.predictAnomaly(current)
        ).thenReturn(
                prediction(current, true)
        );

        MlAnalysisModels.ServiceResult result =
                analysisService(
                        MlHybridProperties.Mode.HYBRID
                ).analyzeLastCompletedWindow(
                        END.plusSeconds(5)
                ).results().getFirst();

        assertEquals(
                MlAnalysisModels.Outcome.ML_UNAVAILABLE,
                result.outcome()
        );

        assertNotNull(
                result.hybridAssessment()
        );

        assertEquals(
                DetectorStatus.UNAVAILABLE,
                result.hybridAssessment()
                        .statisticalStatus()
        );

        assertEquals(
                Trigger.MODEL,
                result.hybridAssessment().trigger()
        );
    }

    @Test
    void shouldPreserveLegacyStatisticalOnlyBehavior() {

        prepareSnapshot(false);

        MlAnomalyAnalysisService service =
                new MlAnomalyAnalysisService(
                        collector,
                        client,
                        new MlAnalysisProperties(
                                5,
                                5,
                                5000,
                                10000,
                                25
                        )
                );

        MlAnalysisModels.ServiceResult result =
                service.analyzeLastCompletedWindow(
                        END.plusSeconds(5)
                ).results().getFirst();

        assertEquals(
                MlAnalysisModels.Outcome.INSUFFICIENT_HISTORY,
                result.outcome()
        );

        assertNull(
                result.hybridAssessment()
        );

        verify(
                client,
                never()
        ).extractFeatures(any());

        verify(
                client,
                never()
        ).predictAnomaly(any());
    }

    private MlHybridAssessmentService engine(
            MlHybridProperties.Mode mode
    ) {

        return new MlHybridAssessmentService(
                client,
                new MlHybridProperties(mode)
        );
    }

    private MlAnomalyAnalysisService analysisService(
            MlHybridProperties.Mode mode
    ) {

        return new MlAnomalyAnalysisService(
                collector,
                client,
                new MlAnalysisProperties(
                        5,
                        5,
                        5000,
                        10000,
                        25
                ),
                engine(mode)
        );
    }

    private void prepareSnapshot(
            boolean historicalLogs
    ) {

        MlApi.FeatureExtractionRequest currentRequest =
                logRequest(
                        START,
                        20,
                        10
                );

        Instant baselineStart =
                START.minusSeconds(300);

        MlApi.FeatureExtractionRequest baselineRequest =
                logRequest(
                        baselineStart,
                        historicalLogs ? 20 : 0,
                        historicalLogs ? 1 : 0
                );

        when(
                collector.discoverActiveServices(
                        START,
                        END
                )
        ).thenReturn(
                new MlAnalysisModels.Discovery(
                        List.of(SERVICE),
                        false
                )
        );

        when(
                collector.collect(
                        SERVICE,
                        END
                )
        ).thenReturn(
                new MlAnalysisModels.WindowSnapshot(
                        List.of(baselineRequest),
                        currentRequest
                )
        );

        when(
                client.extractFeatures(currentRequest)
        ).thenReturn(current);

        if (historicalLogs) {

            when(
                    client.extractFeatures(baselineRequest)
            ).thenReturn(
                    vector(
                            baselineStart,
                            20,
                            1,
                            300
                    )
            );
        }
    }

    private MlAnalysisModels.ServiceResult statistical(
            boolean anomaly
    ) {

        MlApi.AnomalyDetectionResponse response =
                new MlApi.AnomalyDetectionResponse(
                        SERVICE,

                        anomaly
                                ? MlApi.AssessmentStatus.ANOMALY_DETECTED
                                : MlApi.AssessmentStatus.NO_ANOMALY_DETECTED,

                        anomaly,
                        true,
                        3.0,
                        current,
                        List.of()
                );

        return MlAnalysisModels.ServiceResult.assessed(
                SERVICE,
                response
        );
    }

    private static MlModelApi.PredictionResponse prediction(
            MlApi.FeatureVector vector,
            boolean anomaly
    ) {

        return new MlModelApi.PredictionResponse(
                vector.serviceName(),
                vector.windowStart(),
                vector.windowEnd(),
                "IsolationForest",
                "1.0",
                "1.0",
                anomaly ? 0.68 : 0.41,
                0.5475516268099264,
                anomaly,
                Map.of(
                        "error_rate",
                        vector.errorRate(),

                        "warning_rate",
                        vector.warningRate(),

                        "logs_per_minute",
                        vector.logsPerMinute(),

                        "unique_template_ratio",
                        vector.uniqueMessageTemplates()
                                / (double) vector.totalLogs()
                )
        );
    }

    private static MlApi.FeatureVector vector(
            Instant start,
            int total,
            int errors,
            int duration
    ) {

        int warnings = 1;

        return new MlApi.FeatureVector(
                SERVICE,
                start,
                start.plusSeconds(duration),
                (double) duration,
                total,
                errors,
                warnings,
                errors / (double) total,
                warnings / (double) total,
                total * 60.0 / duration,
                1,
                Map.of(
                        "TRACE", 0,
                        "DEBUG", 0,
                        "INFO", total - errors - warnings,
                        "WARN", warnings,
                        "ERROR", errors
                )
        );
    }

    private static MlApi.FeatureExtractionRequest logRequest(
            Instant start,
            int total,
            int errors
    ) {

        List<MlApi.LogSample> logs =
                IntStream.range(0, total)

                        .mapToObj(index ->
                                new MlApi.LogSample(
                                        null,
                                        SERVICE,

                                        index < errors
                                                ? "ERROR"
                                                : index == errors
                                                        ? "WARN"
                                                        : "INFO",

                                        "Synthetic event",
                                        start,
                                        null
                                )
                        )

                        .toList();

        return new MlApi.FeatureExtractionRequest(
                SERVICE,
                start,
                start.plusSeconds(300),
                logs
        );
    }
}
