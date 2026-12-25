package com.aiops.incidentplatform.ml.integration;

import com.aiops.incidentplatform.config.PostgresTestConfiguration;

import com.aiops.incidentplatform.logs.entity.LogEventEntity;
import com.aiops.incidentplatform.logs.model.LogLevel;
import com.aiops.incidentplatform.logs.repository.LogEventRepository;

import com.aiops.incidentplatform.incidents.repository.IncidentRepository;

import com.aiops.incidentplatform.ml.incident.MlIncidentDetectionService;
import com.aiops.incidentplatform.ml.incident.MlIncidentModels;
import com.aiops.incidentplatform.ml.incident.MlIncidentService;
import com.aiops.incidentplatform.ml.incident.MlIncidentStore;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.closeTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(
        properties = {
                "aiops.detection.scheduling-enabled=false",
                "aiops.ml.analysis.scheduling-enabled=false",
                "aiops.ml.analysis.window-minutes=5",
                "aiops.ml.analysis.baseline-windows=5",
                "aiops.ml.hybrid.mode=HYBRID"
        }
)
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@EnabledIfEnvironmentVariable(
        named = "AIOPS_ML_LIVE_TEST",
        matches = "true"
)
class MlLiveHybridPipelineIntegrationTest {

    private static final Instant WINDOW_END =
            Instant.parse("2036-01-02T00:30:00Z");

    private static final Instant WINDOW_START =
            WINDOW_END.minusSeconds(300);

    private static final Instant DETECTION_TIME =
            WINDOW_END.plusSeconds(10);

    private static final int LOGS_PER_WINDOW = 67;

    private static final int ANOMALOUS_ERROR_COUNT = 30;

    private static final List<String> ERROR_TEMPLATES =
            List.of(
                    "Database connection refused",
                    "Database connection pool exhausted",
                    "Transaction execution failed",
                    "Database request timed out"
            );

    private static final List<String> INFO_TEMPLATES =
            List.of(
                    "Application request received",
                    "Application request completed",
                    "Background operation completed",
                    "Service heartbeat successful",
                    "Application cache refreshed"
            );

    @Autowired
    private LogEventRepository logRepository;

    @Autowired
    private IncidentRepository incidentRepository;

    @Autowired
    private MlIncidentDetectionService detector;

    @Autowired
    private MlIncidentService incidentService;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldGenerateIncidentWhenBothDetectorsIdentifyAnomaly()
            throws Exception {

        verifyScenario(
                true,
                "BOTH",
                true
        );
    }

    @Test
    void shouldGenerateModelOnlyIncidentWithoutHistoricalData()
            throws Exception {

        verifyScenario(
                false,
                "MODEL",
                false
        );
    }

    private void verifyScenario(
            boolean includeHistoricalData,
            String expectedTrigger,
            boolean expectStatisticalEvidence
    ) throws Exception {

        String serviceName =
                "ml-live-hybrid-"
                + UUID.randomUUID();

        JdbcClient jdbc =
                JdbcClient.create(dataSource);

        try {

            seedScenario(
                    serviceName,
                    includeHistoricalData
            );

            MlIncidentModels.RunSummary firstRun =
                    detector.detectLastCompletedWindow(
                            DETECTION_TIME
                    );

            assertEquals(
                    WINDOW_START,
                    firstRun.windowStart()
            );

            assertEquals(
                    WINDOW_END,
                    firstRun.windowEnd()
            );

            assertEquals(
                    1,
                    firstRun.created(),
                    "Expected one incident: " + firstRun
            );

            assertEquals(
                    0,
                    firstRun.failed(),
                    "Unexpected detection failure: " + firstRun
            );

            assertEquals(
                    0,
                    firstRun.duplicates()
            );

            UUID incidentId =
                    findIncidentId(
                            jdbc,
                            serviceName
                    );

            var incident =
                    incidentRepository.findById(
                            incidentId
                    ).orElseThrow();

            assertEquals(
                    serviceName,
                    incident.getServiceName()
            );

            var evidence =
                    incidentService.findHybridEvidence(
                            incidentId
                    ).orElseThrow();

            assertEquals(
                    incidentId,
                    evidence.incidentId()
            );

            var prediction =
                    evidence.evidence()
                            .model()
                            .prediction();

            assertNotNull(
                    prediction,
                    "Real model prediction must be persisted"
            );

            assertTrue(
                    prediction.isAnomaly(),
                    "The reference model must classify the error spike as anomalous"
            );

            assertEquals(
                    "IsolationForest",
                    prediction.algorithm()
            );

            assertEquals(
                    serviceName,
                    prediction.serviceName()
            );

            assertEquals(
                    WINDOW_START,
                    prediction.windowStart()
            );

            assertEquals(
                    WINDOW_END,
                    prediction.windowEnd()
            );

            assertTrue(
                    prediction.anomalyScore()
                            >= prediction.threshold()
            );

            verifyHybridEvidenceEndpoint(
                    incidentId,
                    serviceName,
                    expectedTrigger
            );

            verifyStatisticalEvidence(
                    incidentId,
                    expectStatisticalEvidence
            );

            MlIncidentModels.RunSummary secondRun =
                    detector.detectLastCompletedWindow(
                            DETECTION_TIME.plusSeconds(10)
                    );

            assertEquals(
                    0,
                    secondRun.created()
            );

            assertEquals(
                    1,
                    secondRun.duplicates()
            );

            assertEquals(
                    0,
                    secondRun.failed()
            );

            assertEquals(
                    1L,
                    countIncidents(
                            jdbc,
                            serviceName
                    )
            );

            assertEquals(
                    evidence,
                    incidentService.findHybridEvidence(
                            incidentId
                    ).orElseThrow(),
                    "Duplicate detection must not overwrite original evidence"
            );

            System.out.printf(
                    "Live hybrid scenario: trigger=%s, "
                    + "modelVersion=%s, score=%.6f, "
                    + "threshold=%.6f%n",

                    expectedTrigger,
                    prediction.modelVersion(),
                    prediction.anomalyScore(),
                    prediction.threshold()
            );

        } finally {

            cleanup(
                    jdbc,
                    serviceName
            );
        }
    }

    private void seedScenario(
            String serviceName,
            boolean includeHistoricalData
    ) {

        List<LogEventEntity> events =
                new ArrayList<>();

        if (includeHistoricalData) {

            for (
                    int window = 5;
                    window >= 1;
                    window--
            ) {

                Instant historicalStart =
                        WINDOW_START.minusSeconds(
                                window * 300L
                        );

                addWindow(
                        events,
                        serviceName,
                        historicalStart,
                        1
                );
            }
        }

        addWindow(
                events,
                serviceName,
                WINDOW_START,
                ANOMALOUS_ERROR_COUNT
        );

        logRepository.saveAllAndFlush(
                events
        );
    }

    private void addWindow(
            List<LogEventEntity> events,
            String serviceName,
            Instant windowStart,
            int errorCount
    ) {

        for (
                int index = 0;
                index < LOGS_PER_WINDOW;
                index++
        ) {

            boolean error =
                    index < errorCount;

            LogLevel level =
                    error
                            ? LogLevel.ERROR
                            : LogLevel.INFO;

            String message =
                    error
                            ? ERROR_TEMPLATES.get(
                                    index % ERROR_TEMPLATES.size()
                            )
                            : INFO_TEMPLATES.get(
                                    (index - errorCount)
                                            % INFO_TEMPLATES.size()
                            );

            Instant timestamp =
                    windowStart.plusSeconds(
                            index * 4L
                    );

            events.add(
                    new LogEventEntity(
                            UUID.randomUUID(),
                            serviceName,
                            level,
                            message,
                            timestamp,
                            timestamp.plusSeconds(1)
                    )
            );
        }
    }

    private UUID findIncidentId(
            JdbcClient jdbc,
            String serviceName
    ) {

        return jdbc.sql("""
                        SELECT id
                        FROM incidents
                        WHERE service_name = :serviceName
                          AND rule_code = :ruleCode
                        """)
                .param(
                        "serviceName",
                        serviceName
                )
                .param(
                        "ruleCode",
                        MlIncidentStore.RULE_CODE
                )
                .query(UUID.class)
                .single();
    }

    private long countIncidents(
            JdbcClient jdbc,
            String serviceName
    ) {

        return jdbc.sql("""
                        SELECT COUNT(*)
                        FROM incidents
                        WHERE service_name = :serviceName
                          AND rule_code = :ruleCode
                        """)
                .param(
                        "serviceName",
                        serviceName
                )
                .param(
                        "ruleCode",
                        MlIncidentStore.RULE_CODE
                )
                .query(Long.class)
                .single();
    }

    private void verifyHybridEvidenceEndpoint(
            UUID incidentId,
            String serviceName,
            String expectedTrigger
    ) throws Exception {

        mockMvc.perform(
                        get(
                                "/api/v1/incidents/{id}/hybrid-evidence",
                                incidentId
                        )
                )
                .andExpect(
                        status().isOk()
                )
                .andExpect(
                        jsonPath("$.incidentId")
                                .value(incidentId.toString())
                )
                .andExpect(
                        jsonPath("$.evidence.mode")
                                .value("HYBRID")
                )
                .andExpect(
                        jsonPath("$.evidence.decision")
                                .value("ANOMALY_DETECTED")
                )
                .andExpect(
                        jsonPath("$.evidence.trigger")
                                .value(expectedTrigger)
                )
                .andExpect(
                        jsonPath("$.evidence.current.serviceName")
                                .value(serviceName)
                )
                .andExpect(
                        jsonPath("$.evidence.current.totalLogs")
                                .value(LOGS_PER_WINDOW)
                )
                .andExpect(
                        jsonPath("$.evidence.current.errorCount")
                                .value(ANOMALOUS_ERROR_COUNT)
                )
                .andExpect(
                        jsonPath("$.evidence.model.status")
                                .value("ANOMALOUS")
                )
                .andExpect(
                        jsonPath("$.evidence.model.prediction.algorithm")
                                .value("IsolationForest")
                )
                .andExpect(
                        jsonPath("$.evidence.model.prediction.isAnomaly")
                                .value(true)
                )
                .andExpect(
                        jsonPath("$.evidence.model.prediction.modelVersion")
                                .isNotEmpty()
                )
                .andExpect(
                        jsonPath(
                                "$.evidence.model.prediction.features.error_rate"
                        ).value(
                                closeTo(
                                        ANOMALOUS_ERROR_COUNT
                                                / (double) LOGS_PER_WINDOW,
                                        0.000001
                                ),
                                Double.class
                        )
                );
    }

    private void verifyStatisticalEvidence(
            UUID incidentId,
            boolean expected
    ) throws Exception {

        if (expected) {

            assertTrue(
                    incidentService.findEvidence(
                            incidentId
                    ).isPresent()
            );

            mockMvc.perform(
                            get(
                                    "/api/v1/incidents/{id}/anomaly-evidence",
                                    incidentId
                            )
                    )
                    .andExpect(
                            status().isOk()
                    )
                    .andExpect(
                            jsonPath("$.assessment.isAnomaly")
                                    .value(true)
                    );

        } else {

            assertTrue(
                    incidentService.findEvidence(
                            incidentId
                    ).isEmpty(),
                    "Model-only incidents must not fabricate statistical evidence"
            );

            mockMvc.perform(
                            get(
                                    "/api/v1/incidents/{id}/anomaly-evidence",
                                    incidentId
                            )
                    )
                    .andExpect(
                            status().isNotFound()
                    );
        }
    }

    private void cleanup(
            JdbcClient jdbc,
            String serviceName
    ) {

        jdbc.sql("""
                        DELETE FROM incidents
                        WHERE service_name = :serviceName
                        """)
                .param(
                        "serviceName",
                        serviceName
                )
                .update();

        jdbc.sql("""
                        DELETE FROM log_events
                        WHERE service_name = :serviceName
                        """)
                .param(
                        "serviceName",
                        serviceName
                )
                .update();
    }
}
