package com.aiops.incidentplatform.ml.incident;

import com.aiops.incidentplatform.ml.analysis.MlAnalysisModels;
import com.aiops.incidentplatform.ml.analysis.MlAnomalyAnalysisService;

import com.aiops.incidentplatform.ml.config.MlAnalysisProperties;
import com.aiops.incidentplatform.ml.dto.MlApi;

import com.aiops.incidentplatform.ml.scheduler.MlAnomalyIncidentScheduler;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MlIncidentDetectionServiceTest {

    private static final Instant END =
            Instant.parse(
                    "2026-12-23T10:05:00Z"
            );

    private static final Instant START =
            END.minusSeconds(300);

    private static final Instant NOW =
            END.plusSeconds(10);

    @Test
    void shouldSummarizeDetectionOutcomes() {

        MlAnomalyAnalysisService analysis =
                mock(
                        MlAnomalyAnalysisService.class
                );

        MlIncidentService incidents =
                mock(
                        MlIncidentService.class
                );

        MlApi.AnomalyDetectionResponse anomalous =
                mock(
                        MlApi.AnomalyDetectionResponse.class
                );

        MlApi.AnomalyDetectionResponse duplicate =
                mock(
                        MlApi.AnomalyDetectionResponse.class
                );

        MlApi.AnomalyDetectionResponse normal =
                mock(
                        MlApi.AnomalyDetectionResponse.class
                );

        when(
                analysis.analyzeLastCompletedWindow(
                        NOW
                )
        ).thenReturn(
                new MlAnalysisModels.RunResult(
                        START,
                        END,
                        true,

                        List.of(

                                MlAnalysisModels.ServiceResult.assessed(
                                        "payment",
                                        anomalous
                                ),

                                MlAnalysisModels.ServiceResult.assessed(
                                        "order",
                                        duplicate
                                ),

                                MlAnalysisModels.ServiceResult.assessed(
                                        "inventory",
                                        normal
                                ),

                                MlAnalysisModels.ServiceResult.skipped(
                                        "notification",
                                        MlAnalysisModels.Outcome.INSUFFICIENT_HISTORY
                                ),

                                MlAnalysisModels.ServiceResult.skipped(
                                        "tracking",
                                        MlAnalysisModels.Outcome.WINDOW_LIMIT_EXCEEDED
                                ),

                                MlAnalysisModels.ServiceResult.skipped(
                                        "another-service",
                                        MlAnalysisModels.Outcome.ML_UNAVAILABLE
                                )
                        )
                )
        );

        when(
                incidents.persistIfAnomalous(
                        anomalous,
                        NOW
                )
        ).thenReturn(
                new MlIncidentModels.WriteResult(
                        MlIncidentModels.WriteOutcome.CREATED,
                        UUID.randomUUID()
                )
        );

        when(
                incidents.persistIfAnomalous(
                        duplicate,
                        NOW
                )
        ).thenReturn(
                new MlIncidentModels.WriteResult(
                        MlIncidentModels.WriteOutcome.DUPLICATE,
                        null
                )
        );

        when(
                incidents.persistIfAnomalous(
                        normal,
                        NOW
                )
        ).thenReturn(
                new MlIncidentModels.WriteResult(
                        MlIncidentModels.WriteOutcome.NOT_FLAGGED,
                        null
                )
        );

        MlIncidentDetectionService detector =
                new MlIncidentDetectionService(
                        analysis,
                        incidents
                );

        MlIncidentModels.RunSummary result =
                detector.detectLastCompletedWindow(
                        NOW
                );

        assertEquals(1, result.created());
        assertEquals(1, result.duplicates());
        assertEquals(1, result.notFlagged());
        assertEquals(1, result.skipped());
        assertEquals(1, result.limited());
        assertEquals(1, result.failed());

        assertTrue(
                result.serviceLimitExceeded()
        );
    }

    @Test
    void shouldIsolateIncidentPersistenceFailure() {

        MlAnomalyAnalysisService analysis =
                mock(
                        MlAnomalyAnalysisService.class
                );

        MlIncidentService incidents =
                mock(
                        MlIncidentService.class
                );

        MlApi.AnomalyDetectionResponse first =
                mock(
                        MlApi.AnomalyDetectionResponse.class
                );

        MlApi.AnomalyDetectionResponse second =
                mock(
                        MlApi.AnomalyDetectionResponse.class
                );

        when(
                analysis.analyzeLastCompletedWindow(
                        NOW
                )
        ).thenReturn(
                new MlAnalysisModels.RunResult(
                        START,
                        END,
                        false,

                        List.of(

                                MlAnalysisModels.ServiceResult.assessed(
                                        "first-service",
                                        first
                                ),

                                MlAnalysisModels.ServiceResult.assessed(
                                        "second-service",
                                        second
                                )
                        )
                )
        );

        when(
                incidents.persistIfAnomalous(
                        first,
                        NOW
                )
        ).thenThrow(
                new IllegalStateException(
                        "Synthetic persistence failure"
                )
        );

        when(
                incidents.persistIfAnomalous(
                        second,
                        NOW
                )
        ).thenReturn(
                new MlIncidentModels.WriteResult(
                        MlIncidentModels.WriteOutcome.CREATED,
                        UUID.randomUUID()
                )
        );

        MlIncidentDetectionService detector =
                new MlIncidentDetectionService(
                        analysis,
                        incidents
                );

        MlIncidentModels.RunSummary result =
                detector.detectLastCompletedWindow(
                        NOW
                );

        assertEquals(
                1,
                result.created()
        );

        assertEquals(
                1,
                result.failed()
        );
    }

    @Test
    void shouldNotRepeatSuccessfulWindow() {

        MlIncidentDetectionService detector =
                mock(
                        MlIncidentDetectionService.class
                );

        when(
                detector.detectLastCompletedWindow(
                        NOW
                )
        ).thenReturn(
                summary(END, 0)
        );

        Instant next =
                NOW.plusSeconds(300);

        when(
                detector.detectLastCompletedWindow(
                        next
                )
        ).thenReturn(
                summary(
                        END.plusSeconds(300),
                        0
                )
        );

        MlAnomalyIncidentScheduler scheduler =
                scheduler(detector);

        scheduler.runAt(NOW);

        scheduler.runAt(
                NOW.plusSeconds(30)
        );

        scheduler.runAt(next);

        verify(detector)
                .detectLastCompletedWindow(
                        NOW
                );

        verify(
                detector,
                never()
        ).detectLastCompletedWindow(
                NOW.plusSeconds(30)
        );

        verify(detector)
                .detectLastCompletedWindow(
                        next
                );
    }

    @Test
    void shouldRetryFailedWindow() {

        MlIncidentDetectionService detector =
                mock(
                        MlIncidentDetectionService.class
                );

        Instant retry =
                NOW.plusSeconds(30);

        when(
                detector.detectLastCompletedWindow(
                        NOW
                )
        ).thenReturn(
                summary(END, 1)
        );

        when(
                detector.detectLastCompletedWindow(
                        retry
                )
        ).thenReturn(
                summary(END, 0)
        );

        MlAnomalyIncidentScheduler scheduler =
                scheduler(detector);

        scheduler.runAt(NOW);

        scheduler.runAt(retry);

        scheduler.runAt(
                retry.plusSeconds(30)
        );

        verify(detector)
                .detectLastCompletedWindow(
                        NOW
                );

        verify(detector)
                .detectLastCompletedWindow(
                        retry
                );

        verify(
                detector,
                never()
        ).detectLastCompletedWindow(
                retry.plusSeconds(30)
        );
    }

    private MlAnomalyIncidentScheduler scheduler(
            MlIncidentDetectionService detector
    ) {

        return new MlAnomalyIncidentScheduler(
                detector,

                new MlAnalysisProperties(
                        5,
                        5,
                        5000,
                        10000,
                        25
                )
        );
    }

    private MlIncidentModels.RunSummary summary(
            Instant end,
            int failed
    ) {

        return new MlIncidentModels.RunSummary(
                end.minusSeconds(300),
                end,
                0,
                0,
                0,
                0,
                0,
                failed,
                false
        );
    }
}
