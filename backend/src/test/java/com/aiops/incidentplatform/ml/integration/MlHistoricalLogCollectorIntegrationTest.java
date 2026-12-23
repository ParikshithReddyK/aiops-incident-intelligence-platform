package com.aiops.incidentplatform.ml.integration;

import com.aiops.incidentplatform.config.PostgresTestConfiguration;

import com.aiops.incidentplatform.logs.entity.LogEventEntity;
import com.aiops.incidentplatform.logs.model.LogLevel;
import com.aiops.incidentplatform.logs.repository.LogEventRepository;

import com.aiops.incidentplatform.ml.analysis.MlAnalysisModels;
import com.aiops.incidentplatform.ml.analysis.MlHistoricalLogCollector;
import com.aiops.incidentplatform.ml.exception.MlCollectionLimitException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.Instant;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
        properties = {
                "aiops.detection.scheduling-enabled=false",
                "aiops.ml.analysis.window-minutes=5",
                "aiops.ml.analysis.baseline-windows=5",
                "aiops.ml.analysis.max-logs-per-window=3",
                "aiops.ml.analysis.max-logs-per-analysis=8",
                "aiops.ml.analysis.max-services-per-run=2"
        }
)
@Import(PostgresTestConfiguration.class)
class MlHistoricalLogCollectorIntegrationTest {

    private static final Instant END =
            Instant.parse(
                    "2035-01-01T00:30:00Z"
            );

    private static final Instant CURRENT_START =
            END.minusSeconds(300);

    private static final Instant OLDEST_START =
            END.minusSeconds(1800);

    @Autowired
    private LogEventRepository repository;

    @Autowired
    private MlHistoricalLogCollector collector;

    private final List<UUID> createdIds =
            new ArrayList<>();

    @AfterEach
    void cleanUp() {

        repository.deleteAllById(
                createdIds
        );
    }

    @Test
    void shouldCollectHistoricalAndCurrentWindows() {

        String service =
                uniqueService("payment");

        saveLog(
                service,
                OLDEST_START
        );

        saveLog(
                service,
                OLDEST_START.plusSeconds(300)
        );

        saveLog(
                service,
                CURRENT_START
        );

        saveLog(
                service,
                CURRENT_START.plusSeconds(1)
        );

        /*
         * Both events must be excluded:
         * one is before the baseline, the other
         * is at the exclusive current-window end.
         */
        saveLog(
                service,
                OLDEST_START.minusSeconds(1)
        );

        saveLog(
                service,
                END
        );

        saveLog(
                uniqueService("unrelated"),
                CURRENT_START
        );

        MlAnalysisModels.WindowSnapshot result =
                collector.collect(
                        service,
                        END
                );

        assertEquals(
                5,
                result.baseline().size()
        );

        assertEquals(
                OLDEST_START,
                result.baseline()
                        .getFirst()
                        .windowStart()
        );

        assertEquals(
                1,
                result.baseline()
                        .get(0)
                        .logs()
                        .size()
        );

        assertEquals(
                1,
                result.baseline()
                        .get(1)
                        .logs()
                        .size()
        );

        assertTrue(
                result.baseline()
                        .get(2)
                        .logs()
                        .isEmpty()
        );

        assertEquals(
                2,
                result.current()
                        .logs()
                        .size()
        );

        assertEquals(
                CURRENT_START,
                result.current()
                        .windowStart()
        );

        assertEquals(
                END,
                result.current()
                        .windowEnd()
        );

        assertEquals(
                CURRENT_START,
                result.current()
                        .logs()
                        .getFirst()
                        .timestamp()
        );

        assertTrue(
                result.current()
                        .logs()
                        .stream()

                        .allMatch(
                                log ->
                                        service.equals(
                                                log.serviceName()
                                        )
                        )
        );
    }

    @Test
    void shouldDiscoverOnlyActiveServices() {

        String active =
                uniqueService("active");

        String historical =
                uniqueService("historical");

        String exclusiveEnd =
                uniqueService("exclusive-end");

        saveLog(
                active,
                CURRENT_START
        );

        saveLog(
                active,
                CURRENT_START.plusSeconds(10)
        );

        saveLog(
                historical,
                CURRENT_START.minusSeconds(1)
        );

        saveLog(
                exclusiveEnd,
                END
        );

        MlAnalysisModels.Discovery result =
                collector.discoverActiveServices(
                        CURRENT_START,
                        END
                );

        assertEquals(
                List.of(active),
                result.serviceNames()
        );

        assertFalse(
                result.serviceLimitExceeded()
        );
    }

    @Test
    void shouldRejectWindowAboveLogLimit() {

        String service =
                uniqueService("window-limit");

        for (
                int index = 0;
                index < 4;
                index++
        ) {

            saveLog(
                    service,
                    CURRENT_START.plusSeconds(index)
            );
        }

        MlCollectionLimitException exception =
                assertThrows(
                        MlCollectionLimitException.class,

                        () -> collector.collect(
                                service,
                                END
                        )
                );

        assertEquals(
                MlCollectionLimitException.LimitType.WINDOW,
                exception.getLimitType()
        );
    }

    @Test
    void shouldRejectOversizedAnalysis() {

        String service =
                uniqueService("analysis-limit");

        for (
                int index = 0;
                index < 3;
                index++
        ) {

            saveLog(
                    service,
                    OLDEST_START.plusSeconds(index)
            );

            saveLog(
                    service,
                    OLDEST_START.plusSeconds(
                            300L + index
                    )
            );

            saveLog(
                    service,
                    CURRENT_START.plusSeconds(index)
            );
        }

        MlCollectionLimitException exception =
                assertThrows(
                        MlCollectionLimitException.class,

                        () -> collector.collect(
                                service,
                                END
                        )
                );

        assertEquals(
                MlCollectionLimitException.LimitType.ANALYSIS,
                exception.getLimitType()
        );
    }

    @Test
    void shouldReportTruncatedServiceDiscovery() {

        String prefix =
                uniqueService("discovery");

        String first =
                prefix + "-a";

        String second =
                prefix + "-b";

        String third =
                prefix + "-c";

        saveLog(
                first,
                CURRENT_START
        );

        saveLog(
                second,
                CURRENT_START
        );

        saveLog(
                third,
                CURRENT_START
        );

        MlAnalysisModels.Discovery result =
                collector.discoverActiveServices(
                        CURRENT_START,
                        END
                );

        assertEquals(
                2,
                result.serviceNames().size()
        );

        assertEquals(
                List.of(
                        first,
                        second
                ),

                result.serviceNames()
        );

        assertTrue(
                result.serviceLimitExceeded()
        );
    }

    private void saveLog(
            String serviceName,
            Instant timestamp
    ) {

        UUID id =
                UUID.randomUUID();

        createdIds.add(id);

        repository.save(
                new LogEventEntity(
                        id,
                        serviceName,
                        LogLevel.INFO,
                        "Synthetic ML integration event",
                        timestamp,
                        timestamp.plusSeconds(1)
                )
        );
    }

    private String uniqueService(
            String prefix
    ) {

        return prefix
                + "-"
                + UUID.randomUUID();
    }
}
