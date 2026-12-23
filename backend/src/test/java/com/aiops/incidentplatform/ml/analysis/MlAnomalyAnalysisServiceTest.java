package com.aiops.incidentplatform.ml.analysis;

import com.aiops.incidentplatform.ml.client.MlServiceClient;
import com.aiops.incidentplatform.ml.config.MlAnalysisProperties;
import com.aiops.incidentplatform.ml.dto.MlApi;

import com.aiops.incidentplatform.ml.exception.MlCollectionLimitException;
import com.aiops.incidentplatform.ml.exception.MlServiceException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import org.mockito.ArgumentCaptor;

import java.time.Instant;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MlAnomalyAnalysisServiceTest {

    private static final String PAYMENT =
            "payment-service";

    private static final String ORDER =
            "order-service";

    private static final Instant END =
            Instant.parse(
                    "2026-12-23T10:05:00Z"
            );

    private static final Instant START =
            END.minusSeconds(300);

    private static final Instant NOW =
            END.plusSeconds(125);

    private MlHistoricalLogCollector collector;

    private MlServiceClient client;

    private MlAnomalyAnalysisService service;

    @BeforeEach
    void setUp() {

        collector = mock(
                MlHistoricalLogCollector.class
        );

        client = mock(
                MlServiceClient.class
        );

        MlAnalysisProperties properties =
                new MlAnalysisProperties(
                        5,
                        5,
                        5000,
                        10000,
                        25
                );

        service = new MlAnomalyAnalysisService(
                collector,
                client,
                properties
        );
    }

    @Test
    void shouldAnalyzeLastCompletedWindow() {

        discover(PAYMENT);

        when(
                collector.collect(
                        PAYMENT,
                        END
                )
        ).thenReturn(
                snapshot(
                        PAYMENT,
                        true,
                        true
                )
        );

        stubSuccessfulClient();

        MlAnalysisModels.RunResult result =
                service.analyzeLastCompletedWindow(
                        NOW
                );

        assertEquals(
                START,
                result.windowStart()
        );

        assertEquals(
                END,
                result.windowEnd()
        );

        assertEquals(
                1,
                result.results().size()
        );

        assertEquals(
                MlAnalysisModels.Outcome.ASSESSED,
                result.results().getFirst().outcome()
        );

        verify(
                client,
                times(6)
        ).extractFeatures(any());

        ArgumentCaptor<MlApi.AnomalyDetectionRequest> captor =
                ArgumentCaptor.forClass(
                        MlApi.AnomalyDetectionRequest.class
                );

        verify(client)
                .detectAnomalies(
                        captor.capture()
                );

        MlApi.AnomalyDetectionRequest request =
                captor.getValue();

        assertEquals(
                5,
                request.baseline().size()
        );

        assertEquals(
                START.minusSeconds(1500),
                request.baseline()
                        .getFirst()
                        .windowStart()
        );

        assertEquals(
                START,
                request.baseline()
                        .getLast()
                        .windowEnd()
        );

        assertEquals(
                START,
                request.current().windowStart()
        );

        assertEquals(
                END,
                request.current().windowEnd()
        );
    }

    @Test
    void shouldSkipWhenNoServicesAreActive() {

        when(
                collector.discoverActiveServices(
                        START,
                        END
                )
        ).thenReturn(
                new MlAnalysisModels.Discovery(
                        List.of(),
                        false
                )
        );

        MlAnalysisModels.RunResult result =
                service.analyzeLastCompletedWindow(
                        END
                );

        assertTrue(
                result.results().isEmpty()
        );

        verifyNoInteractions(client);
    }

    @Test
    void shouldSkipServiceWithoutHistory() {

        discover(PAYMENT);

        when(
                collector.collect(
                        PAYMENT,
                        END
                )
        ).thenReturn(
                snapshot(
                        PAYMENT,
                        false,
                        true
                )
        );

        MlAnalysisModels.RunResult result =
                service.analyzeLastCompletedWindow(
                        NOW
                );

        assertEquals(
                MlAnalysisModels.Outcome.INSUFFICIENT_HISTORY,
                result.results()
                        .getFirst()
                        .outcome()
        );

        verifyNoInteractions(client);
    }

    @Test
    void shouldSkipServiceWithoutCurrentLogs() {

        discover(PAYMENT);

        when(
                collector.collect(
                        PAYMENT,
                        END
                )
        ).thenReturn(
                snapshot(
                        PAYMENT,
                        true,
                        false
                )
        );

        MlAnalysisModels.RunResult result =
                service.analyzeLastCompletedWindow(
                        NOW
                );

        assertEquals(
                MlAnalysisModels.Outcome.NO_CURRENT_LOGS,
                result.results()
                        .getFirst()
                        .outcome()
        );

        verifyNoInteractions(client);
    }

    @ParameterizedTest
    @EnumSource(
            MlCollectionLimitException.LimitType.class
    )
    void shouldRejectCollectionOverflow(
            MlCollectionLimitException.LimitType limitType
    ) {

        discover(PAYMENT);

        when(
                collector.collect(
                        PAYMENT,
                        END
                )
        ).thenThrow(
                new MlCollectionLimitException(
                        limitType
                )
        );

        MlAnalysisModels.RunResult result =
                service.analyzeLastCompletedWindow(
                        NOW
                );

        MlAnalysisModels.Outcome expected =
                limitType
                        == MlCollectionLimitException.LimitType.WINDOW

                        ? MlAnalysisModels.Outcome.WINDOW_LIMIT_EXCEEDED

                        : MlAnalysisModels.Outcome.ANALYSIS_LIMIT_EXCEEDED;

        assertEquals(
                expected,
                result.results()
                        .getFirst()
                        .outcome()
        );

        verifyNoInteractions(client);
    }

    @Test
    void shouldIsolateIndividualServiceFailure() {

        discover(
                PAYMENT,
                ORDER
        );

        when(
                collector.collect(
                        PAYMENT,
                        END
                )
        ).thenReturn(
                snapshot(
                        PAYMENT,
                        true,
                        true
                )
        );

        when(
                collector.collect(
                        ORDER,
                        END
                )
        ).thenReturn(
                snapshot(
                        ORDER,
                        true,
                        true
                )
        );

        when(
                client.extractFeatures(any())
        ).thenAnswer(invocation -> {

            MlApi.FeatureExtractionRequest request =
                    invocation.getArgument(0);

            if (
                    request.serviceName()
                            .equals(PAYMENT)
            ) {

                throw MlServiceException.unavailable();
            }

            return vector(
                    request,
                    request.serviceName()
            );
        });

        when(
                client.detectAnomalies(any())
        ).thenAnswer(invocation -> {

            MlApi.AnomalyDetectionRequest request =
                    invocation.getArgument(0);

            return response(
                    request.current(),
                    false
            );
        });

        MlAnalysisModels.RunResult result =
                service.analyzeLastCompletedWindow(
                        NOW
                );

        assertEquals(
                2,
                result.results().size()
        );

        assertEquals(
                MlAnalysisModels.Outcome.ML_UNAVAILABLE,
                result.results()
                        .getFirst()
                        .outcome()
        );

        assertEquals(
                MlAnalysisModels.Outcome.ASSESSED,
                result.results()
                        .getLast()
                        .outcome()
        );

        verify(
                client,
                times(1)
        ).detectAnomalies(any());
    }

    @Test
    void shouldRejectMismatchedFeatureResponse() {

        discover(PAYMENT);

        when(
                collector.collect(
                        PAYMENT,
                        END
                )
        ).thenReturn(
                snapshot(
                        PAYMENT,
                        true,
                        true
                )
        );

        when(
                client.extractFeatures(any())
        ).thenAnswer(invocation -> {

            MlApi.FeatureExtractionRequest request =
                    invocation.getArgument(0);

            return vector(
                    request,
                    "unexpected-service"
            );
        });

        MlAnalysisModels.RunResult result =
                service.analyzeLastCompletedWindow(
                        NOW
                );

        assertEquals(
                MlAnalysisModels.Outcome.ML_PROTOCOL_ERROR,
                result.results()
                        .getFirst()
                        .outcome()
        );

        verify(
                client,
                never()
        ).detectAnomalies(any());
    }

    @Test
    void shouldRejectContradictoryAssessment() {

        discover(PAYMENT);

        when(
                collector.collect(
                        PAYMENT,
                        END
                )
        ).thenReturn(
                snapshot(
                        PAYMENT,
                        true,
                        true
                )
        );

        when(
                client.extractFeatures(any())
        ).thenAnswer(invocation -> {

            MlApi.FeatureExtractionRequest request =
                    invocation.getArgument(0);

            return vector(
                    request,
                    request.serviceName()
            );
        });

        when(
                client.detectAnomalies(any())
        ).thenAnswer(invocation -> {

            MlApi.AnomalyDetectionRequest request =
                    invocation.getArgument(0);

            return response(
                    request.current(),
                    true
            );
        });

        MlAnalysisModels.RunResult result =
                service.analyzeLastCompletedWindow(
                        NOW
                );

        assertEquals(
                MlAnalysisModels.Outcome.ML_PROTOCOL_ERROR,
                result.results()
                        .getFirst()
                        .outcome()
        );
    }

    @Test
    void shouldReportServiceDiscoveryLimit() {

        when(
                collector.discoverActiveServices(
                        START,
                        END
                )
        ).thenReturn(
                new MlAnalysisModels.Discovery(
                        List.of(PAYMENT),
                        true
                )
        );

        when(
                collector.collect(
                        PAYMENT,
                        END
                )
        ).thenReturn(
                snapshot(
                        PAYMENT,
                        false,
                        true
                )
        );

        MlAnalysisModels.RunResult result =
                service.analyzeLastCompletedWindow(
                        NOW
                );

        assertTrue(
                result.serviceLimitExceeded()
        );

        assertEquals(
                1,
                result.results().size()
        );
    }

    private void discover(
            String... services
    ) {

        when(
                collector.discoverActiveServices(
                        START,
                        END
                )
        ).thenReturn(
                new MlAnalysisModels.Discovery(
                        List.of(services),
                        false
                )
        );
    }

    private void stubSuccessfulClient() {

        when(
                client.extractFeatures(any())
        ).thenAnswer(invocation -> {

            MlApi.FeatureExtractionRequest request =
                    invocation.getArgument(0);

            return vector(
                    request,
                    request.serviceName()
            );
        });

        when(
                client.detectAnomalies(any())
        ).thenAnswer(invocation -> {

            MlApi.AnomalyDetectionRequest request =
                    invocation.getArgument(0);

            return response(
                    request.current(),
                    false
            );
        });
    }

    private MlAnalysisModels.WindowSnapshot snapshot(
            String serviceName,
            boolean withHistory,
            boolean withCurrent
    ) {

        List<MlApi.FeatureExtractionRequest> baseline =
                new ArrayList<>();

        for (int index = 0; index < 5; index++) {

            Instant start =
                    START.minusSeconds(
                            (5L - index) * 300
                    );

            baseline.add(
                    window(
                            serviceName,
                            start,
                            withHistory
                    )
            );
        }

        return new MlAnalysisModels.WindowSnapshot(
                baseline,

                window(
                        serviceName,
                        START,
                        withCurrent
                )
        );
    }

    private MlApi.FeatureExtractionRequest window(
            String serviceName,
            Instant start,
            boolean withLogs
    ) {

        List<MlApi.LogSample> logs =
                withLogs

                        ? Collections.nCopies(
                                20,

                                new MlApi.LogSample(
                                        null,
                                        serviceName,
                                        "INFO",
                                        "Synthetic log",
                                        start,
                                        null
                                )
                        )

                        : List.of();

        return new MlApi.FeatureExtractionRequest(
                serviceName,
                start,
                start.plusSeconds(300),
                logs
        );
    }

    private MlApi.FeatureVector vector(
            MlApi.FeatureExtractionRequest request,
            String serviceName
    ) {

        int total = request.logs().size();

        return new MlApi.FeatureVector(
                serviceName,
                request.windowStart(),
                request.windowEnd(),
                300.0,
                total,
                0,
                0,
                0.0,
                0.0,
                total / 5.0,
                total == 0 ? 0 : 1,

                Map.of(
                        "TRACE", 0,
                        "DEBUG", 0,
                        "INFO", total,
                        "WARN", 0,
                        "ERROR", 0
                )
        );
    }

    private MlApi.AnomalyDetectionResponse response(
            MlApi.FeatureVector current,
            boolean contradictory
    ) {

        List<MlApi.MetricAssessment> assessments =
                List.of(
                        normalMetric(
                                "errorRate",
                                0.0,
                                0.05
                        ),

                        normalMetric(
                                "warningRate",
                                0.0,
                                0.05
                        ),

                        normalMetric(
                                "logsPerMinute",
                                current.logsPerMinute(),
                                1.0
                        )
                );

        return new MlApi.AnomalyDetectionResponse(
                current.serviceName(),

                contradictory
                        ? MlApi.AssessmentStatus.ANOMALY_DETECTED
                        : MlApi.AssessmentStatus.NO_ANOMALY_DETECTED,

                contradictory,

                true,

                3.0,

                current,

                assessments
        );
    }

    private MlApi.MetricAssessment normalMetric(
            String metric,
            double value,
            double minimumIncrease
    ) {

        return new MlApi.MetricAssessment(
                metric,
                MlApi.MetricStatus.NORMAL,
                value,
                5,
                value,
                0.0,
                0.0,
                null,
                minimumIncrease,
                "No meaningful deviation"
        );
    }
}
