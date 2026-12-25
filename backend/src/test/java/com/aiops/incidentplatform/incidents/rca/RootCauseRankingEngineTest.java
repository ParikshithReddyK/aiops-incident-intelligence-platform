package com.aiops.incidentplatform.incidents.rca;

import com.aiops.incidentplatform.logs.model.LogLevel;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static com.aiops.incidentplatform.incidents.rca.RootCauseModels.*;
import static org.junit.jupiter.api.Assertions.*;

class RootCauseRankingEngineTest {

    private static final UUID INCIDENT_ID =
            UUID.fromString(
                    "8d70fa2a-c0d4-4c04-980a-ce34a855f57b"
            );

    private static final String SERVICE =
            "payment-service";

    private static final Instant START =
            Instant.parse(
                    "2026-12-25T06:00:00Z"
            );

    private static final Instant END =
            START.plusSeconds(300);

    private final RootCauseRankingEngine engine =
            new RootCauseRankingEngine();

    @ParameterizedTest
    @CsvSource({
            "Database connection refused,DATABASE_CONNECTIVITY",
            "DATABASE CONNECTION POOL EXHAUSTED,DATABASE_CONNECTIVITY",
            "Database request timed out,DATABASE_CONNECTIVITY",
            "java.lang.OutOfMemoryError,RESOURCE_EXHAUSTION",
            "No space left on device,RESOURCE_EXHAUSTION",
            "Invalid credentials,AUTHENTICATION_AUTHORIZATION",
            "Access denied,AUTHENTICATION_AUTHORIZATION",
            "DNS resolution failed,NETWORK_CONNECTIVITY",
            "Connection reset,NETWORK_CONNECTIVITY",
            "Upstream request timed out,DEPENDENCY_TIMEOUT",
            "NullPointerException,APPLICATION_FAILURE"
    })
    void shouldClassifyRecognizedIndicators(
            String message,
            CauseCategory expectedCategory
    ) {

        AnalysisResult result =
                engine.analyze(
                        request(
                                Set.of(),
                                List.of(
                                        signal(
                                                SERVICE,
                                                LogLevel.ERROR,
                                                message,
                                                START
                                        )
                                )
                        )
                );

        assertEquals(
                AnalysisStatus.CANDIDATES_FOUND,
                result.status()
        );

        assertEquals(
                1,
                result.candidates().size()
        );

        assertEquals(
                expectedCategory,
                result.candidates()
                        .getFirst()
                        .category()
        );
    }

    @Test
    void shouldRankDatabaseFailureAboveGenericTimeout() {

        List<LogSignal> logs =
                new ArrayList<>();

        for (int index = 0; index < 5; index++) {

            logs.add(
                    signal(
                            SERVICE,
                            LogLevel.ERROR,
                            "Database connection refused",
                            START.plusSeconds(index)
                    )
            );
        }

        logs.add(
                signal(
                        SERVICE,
                        LogLevel.ERROR,
                        "Upstream request timed out",
                        START.plusSeconds(10)
                )
        );

        AnalysisResult result =
                engine.analyze(
                        request(
                                Set.of(),
                                logs
                        )
                );

        assertEquals(
                2,
                result.candidates().size()
        );

        Candidate first =
                result.candidates()
                        .getFirst();

        assertEquals(
                CauseCategory.DATABASE_CONNECTIVITY,
                first.category()
        );

        assertEquals(
                100,
                first.score()
        );

        assertEquals(
                5,
                first.supportingLogCount()
        );

        assertEquals(
                CauseCategory.DEPENDENCY_TIMEOUT,
                result.candidates()
                        .get(1)
                        .category()
        );
    }

    @Test
    void shouldIncludeExplicitlyRelatedServices() {

        AnalysisResult result =
                engine.analyze(
                        request(
                                Set.of("database-service"),
                                List.of(
                                        signal(
                                                SERVICE,
                                                LogLevel.ERROR,
                                                "Application request timed out",
                                                START.plusSeconds(10)
                                        ),
                                        signal(
                                                "database-service",
                                                LogLevel.ERROR,
                                                "Database connection refused",
                                                START
                                        ),
                                        signal(
                                                "database-service",
                                                LogLevel.ERROR,
                                                "Database connection pool exhausted",
                                                START.plusSeconds(1)
                                        ),
                                        signal(
                                                "unrelated-service",
                                                LogLevel.ERROR,
                                                "Out of memory",
                                                START
                                        )
                                )
                        )
                );

        assertEquals(
                4,
                result.suppliedLogCount()
        );

        assertEquals(
                3,
                result.eligibleLogCount()
        );

        assertEquals(
                "database-service",
                result.candidates()
                        .getFirst()
                        .serviceName()
        );

        assertEquals(
                CauseCategory.DATABASE_CONNECTIVITY,
                result.candidates()
                        .getFirst()
                        .category()
        );

        assertTrue(
                result.candidates()
                        .stream()
                        .noneMatch(
                                candidate ->
                                        candidate.serviceName()
                                                .equals("unrelated-service")
                        )
        );
    }

    @Test
    void shouldRespectHalfOpenWindowAndSeverityFilters() {

        AnalysisResult result =
                engine.analyze(
                        request(
                                Set.of(),
                                List.of(
                                        signal(
                                                SERVICE,
                                                LogLevel.ERROR,
                                                "Database connection refused",
                                                START.minusSeconds(1)
                                        ),
                                        signal(
                                                SERVICE,
                                                LogLevel.ERROR,
                                                "Database connection refused",
                                                START
                                        ),
                                        signal(
                                                SERVICE,
                                                LogLevel.WARN,
                                                "Database connection refused",
                                                END.minusSeconds(1)
                                        ),
                                        signal(
                                                SERVICE,
                                                LogLevel.ERROR,
                                                "Database connection refused",
                                                END
                                        ),
                                        signal(
                                                SERVICE,
                                                LogLevel.INFO,
                                                "Database connection refused",
                                                START
                                        )
                                )
                        )
                );

        assertEquals(
                5,
                result.suppliedLogCount()
        );

        assertEquals(
                2,
                result.eligibleLogCount()
        );

        Candidate candidate =
                result.candidates()
                        .getFirst();

        assertEquals(
                2,
                candidate.supportingLogCount()
        );

        assertEquals(
                1,
                candidate.errorLogCount()
        );

        assertEquals(
                1,
                candidate.warningLogCount()
        );

        assertEquals(
                START,
                candidate.firstObservedAt()
        );

        assertEquals(
                END.minusSeconds(1),
                candidate.lastObservedAt()
        );
    }

    @Test
    void shouldReturnInsufficientEvidenceForUnknownErrors() {

        AnalysisResult result =
                engine.analyze(
                        request(
                                Set.of(),
                                List.of(
                                        signal(
                                                SERVICE,
                                                LogLevel.ERROR,
                                                "Unexpected operation result",
                                                START
                                        )
                                )
                        )
                );

        assertEquals(
                AnalysisStatus.INSUFFICIENT_EVIDENCE,
                result.status()
        );

        assertEquals(
                1,
                result.eligibleLogCount()
        );

        assertEquals(
                0,
                result.matchedLogCount()
        );

        assertEquals(
                1,
                result.unmatchedLogCount()
        );

        assertTrue(
                result.candidates().isEmpty()
        );
    }

    @Test
    void shouldReturnInsufficientEvidenceForEmptyLogs() {

        AnalysisResult result =
                engine.analyze(
                        request(
                                Set.of(),
                                List.of()
                        )
                );

        assertEquals(
                AnalysisStatus.INSUFFICIENT_EVIDENCE,
                result.status()
        );

        assertEquals(
                0,
                result.totalCandidateCount()
        );

        assertTrue(
                result.candidates().isEmpty()
        );
    }

    @Test
    void shouldPreferErrorsOverWarningsWhenOtherFactorsAreEqual() {

        AnalysisResult errors =
                engine.analyze(
                        request(
                                Set.of(),
                                List.of(
                                        signal(
                                                SERVICE,
                                                LogLevel.ERROR,
                                                "Database connection refused",
                                                START
                                        )
                                )
                        )
                );

        AnalysisResult warnings =
                engine.analyze(
                        request(
                                Set.of(),
                                List.of(
                                        signal(
                                                SERVICE,
                                                LogLevel.WARN,
                                                "Database connection refused",
                                                START
                                        )
                                )
                        )
                );

        assertEquals(
                68,
                errors.candidates()
                        .getFirst()
                        .score()
        );

        assertEquals(
                58,
                warnings.candidates()
                        .getFirst()
                        .score()
        );
    }

    @Test
    void shouldKeepCandidatesSeparateAcrossServices() {

        AnalysisResult result =
                engine.analyze(
                        request(
                                Set.of("inventory-service"),
                                List.of(
                                        signal(
                                                SERVICE,
                                                LogLevel.ERROR,
                                                "Database connection refused",
                                                START
                                        ),
                                        signal(
                                                "inventory-service",
                                                LogLevel.ERROR,
                                                "Database connection refused",
                                                START
                                        )
                                )
                        )
                );

        assertEquals(
                2,
                result.candidates().size()
        );

        assertEquals(
                SERVICE,
                result.candidates()
                        .getFirst()
                        .serviceName()
        );

        assertEquals(
                "inventory-service",
                result.candidates()
                        .get(1)
                        .serviceName()
        );
    }

    @Test
    void shouldProduceDeterministicRankingRegardlessOfInputOrder() {

        List<LogSignal> logs =
                new ArrayList<>(
                        List.of(
                                signal(
                                        "service-b",
                                        LogLevel.ERROR,
                                        "Database connection refused",
                                        START
                                ),
                                signal(
                                        "service-a",
                                        LogLevel.ERROR,
                                        "Database connection refused",
                                        START
                                )
                        )
                );

        Set<String> related =
                Set.of(
                        "service-a",
                        "service-b"
                );

        AnalysisResult first =
                engine.analyze(
                        request(
                                related,
                                logs
                        )
                );

        Collections.reverse(logs);

        AnalysisResult second =
                engine.analyze(
                        request(
                                related,
                                logs
                        )
                );

        assertEquals(
                first,
                second
        );

        assertEquals(
                "service-a",
                first.candidates()
                        .getFirst()
                        .serviceName()
        );
    }

    @Test
    void shouldLimitEvidenceAndSaturateScore() {

        List<LogSignal> logs =
                IntStream.range(0, 30)

                        .mapToObj(
                                index -> signal(
                                        SERVICE,
                                        LogLevel.ERROR,
                                        "Database connection refused",
                                        START.plusSeconds(index)
                                )
                        )
                        .toList();

        Candidate candidate =
                engine.analyze(
                        request(
                                Set.of(),
                                logs
                        )
                ).candidates()
                        .getFirst();

        assertEquals(
                100,
                candidate.score()
        );

        assertEquals(
                30,
                candidate.supportingLogCount()
        );

        assertEquals(
                MAX_EVIDENCE_PER_CANDIDATE,
                candidate.evidence().size()
        );

        assertEquals(
                START,
                candidate.firstObservedAt()
        );

        assertEquals(
                START.plusSeconds(29),
                candidate.lastObservedAt()
        );
    }

    @Test
    void shouldNotExposeRawLogMessagesInEvidence() {

        LogSignal log =
                signal(
                        SERVICE,
                        LogLevel.ERROR,
                        "Database connection refused; sensitive-token=test-value",
                        START
                );

        Candidate candidate =
                engine.analyze(
                        request(
                                Set.of(),
                                List.of(log)
                        )
                ).candidates()
                        .getFirst();

        Evidence evidence =
                candidate.evidence()
                        .getFirst();

        assertEquals(
                log.logId(),
                evidence.logId()
        );

        assertEquals(
                "database connection refused",
                evidence.indicator()
        );

        assertFalse(
                evidence.toString()
                        .contains("sensitive-token")
        );

        assertFalse(
                candidate.investigationSteps().isEmpty()
        );
    }

    @Test
    void shouldCountEachLogOnlyOnce() {

        AnalysisResult result =
                engine.analyze(
                        request(
                                Set.of(),
                                List.of(
                                        signal(
                                                SERVICE,
                                                LogLevel.ERROR,
                                                "Database connection refused and request timed out",
                                                START
                                        )
                                )
                        )
                );

        assertEquals(
                1,
                result.matchedLogCount()
        );

        assertEquals(
                1,
                result.totalCandidateCount()
        );

        assertEquals(
                CauseCategory.DATABASE_CONNECTIVITY,
                result.candidates()
                        .getFirst()
                        .category()
        );
    }

    @Test
    void shouldLimitReturnedCandidates() {

        List<LogSignal> logs =
                new ArrayList<>();

        Set<String> related =
                new HashSet<>();

        for (int index = 0; index < 12; index++) {

            String service =
                    "dependency-" + index;

            related.add(service);

            logs.add(
                    signal(
                            service,
                            LogLevel.ERROR,
                            "Database connection refused",
                            START
                    )
            );
        }

        AnalysisResult result =
                engine.analyze(
                        request(
                                related,
                                logs
                        )
                );

        assertEquals(
                12,
                result.totalCandidateCount()
        );

        assertEquals(
                MAX_CANDIDATES,
                result.candidates().size()
        );
    }

    @Test
    void shouldRejectDuplicateLogIds() {

        LogSignal signal =
                signal(
                        SERVICE,
                        LogLevel.ERROR,
                        "Database connection refused",
                        START
                );

        assertThrows(
                IllegalArgumentException.class,

                () -> request(
                        Set.of(),
                        List.of(signal, signal)
                )
        );
    }

    @Test
    void shouldRejectInvalidAnalysisWindow() {

        assertThrows(
                IllegalArgumentException.class,

                () -> new AnalysisRequest(
                        INCIDENT_ID,
                        SERVICE,
                        END,
                        START,
                        Set.of(),
                        List.of()
                )
        );
    }

    @Test
    void shouldRejectExcessiveLogSignals() {

        List<LogSignal> logs =
                IntStream.range(
                                0,
                                MAX_LOG_SIGNALS + 1
                        )
                        .mapToObj(
                                index -> signal(
                                        SERVICE,
                                        LogLevel.ERROR,
                                        "Database connection refused",
                                        START
                                )
                        )
                        .toList();

        assertThrows(
                IllegalArgumentException.class,

                () -> request(
                        Set.of(),
                        logs
                )
        );
    }

    @Test
    void shouldRejectExcessiveRelatedServices() {

        Set<String> related =
                new HashSet<>();

        for (
                int index = 0;
                index <= MAX_RELATED_SERVICES;
                index++
        ) {

            related.add(
                    "service-" + index
            );
        }

        assertThrows(
                IllegalArgumentException.class,

                () -> request(
                        related,
                        List.of()
                )
        );
    }

    private AnalysisRequest request(
            Set<String> relatedServices,
            List<LogSignal> logs
    ) {

        return new AnalysisRequest(

                INCIDENT_ID,

                SERVICE,

                START,

                END,

                relatedServices,

                logs
        );
    }

    private LogSignal signal(
            String serviceName,
            LogLevel level,
            String message,
            Instant timestamp
    ) {

        return new LogSignal(

                UUID.randomUUID(),

                serviceName,

                level,

                message,

                timestamp
        );
    }
}
