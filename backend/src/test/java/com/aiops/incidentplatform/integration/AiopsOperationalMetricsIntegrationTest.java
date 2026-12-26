package com.aiops.incidentplatform.integration;

import com.aiops.incidentplatform.config.PostgresTestConfiguration;

import com.aiops.incidentplatform.incidents.entity.IncidentEntity;
import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.repository.IncidentRepository;

import com.aiops.incidentplatform.incidents.service.IncidentDetectionService;

import com.aiops.incidentplatform.logs.entity.LogEventEntity;
import com.aiops.incidentplatform.logs.model.LogLevel;
import com.aiops.incidentplatform.logs.repository.LogEventRepository;

import com.aiops.incidentplatform.ml.incident.MlIncidentModels;

import com.aiops.incidentplatform.common.metrics.AiopsMetrics;

import io.micrometer.core.instrument.MeterRegistry;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;

import org.springframework.context.annotation.Import;

import org.springframework.http.MediaType;

import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

import static org.hamcrest.Matchers.containsString;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(
        properties = {
                "aiops.detection.enabled=true",
                "aiops.detection.scheduling-enabled=false",
                "aiops.detection.error-frequency.threshold=2",
                "aiops.detection.error-frequency.window-minutes=5",
                "aiops.detection.warning-frequency.enabled=false",
                "aiops.ml.analysis.scheduling-enabled=false"
        }
)
@ActiveProfiles("monitoring")

@AutoConfigureMockMvc

@AutoConfigureMetrics

@Import(PostgresTestConfiguration.class)

class AiopsOperationalMetricsIntegrationTest {

    @Autowired
    private MeterRegistry registry;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private LogEventRepository logRepository;

    @Autowired
    private IncidentRepository incidentRepository;

    @Autowired
    private IncidentDetectionService detectionService;

    @Autowired
    private AiopsMetrics metrics;

    @Test
    void shouldCountCommittedLogIngestion()
            throws Exception {

        double before =
                counterValue(
                        "aiops.logs.ingested",
                        "level", "error"
                );

        ingest(
                uniqueServiceName()
        );

        assertEquals(

                before + 1,

                counterValue(
                        "aiops.logs.ingested",
                        "level", "error"
                )
        );

        mockMvc.perform(
                        get("/actuator/prometheus")
                                .accept(MediaType.TEXT_PLAIN)
                )

                .andExpect(
                        status().isOk()
                )

                .andExpect(
                        content().string(
                                containsString(
                                        "aiops_logs_ingested_total"
                                )
                        )
                );
    }

    @Test
    void shouldNotCountRolledBackLogIngestion() {

        String serviceName =
                uniqueServiceName();

        double before =
                counterValue(
                        "aiops.logs.ingested",
                        "level", "error"
                );

        TransactionTemplate template =
                new TransactionTemplate(
                        transactionManager
                );

        template.executeWithoutResult(
                transaction -> {

                    assertDoesNotThrow(
                            () -> ingest(serviceName)
                    );

                    assertEquals(

                            before,

                            counterValue(
                                    "aiops.logs.ingested",
                                    "level", "error"
                            )
                    );

                    transaction.setRollbackOnly();
                }
        );

        assertEquals(

                before,

                counterValue(
                        "aiops.logs.ingested",
                        "level", "error"
                )
        );
    }

    @Test
    void shouldCountCreatedIncidentsButNotDuplicates() {

        String serviceName =
                uniqueServiceName();

        Instant start =
                Instant.parse(
                        "2036-03-01T00:00:00Z"
                );

        logRepository.saveAllAndFlush(
                List.of(
                        log(serviceName, start),

                        log(
                                serviceName,
                                start.plusSeconds(1)
                        )
                )
        );

        double before =
                counterValue(
                        "aiops.incidents.detected"
                );

        long timerBefore =
                timerCount(
                        "aiops.detection.duration",
                        "outcome", "success"
                );

        int first =
                detectionService.detectLastCompletedWindow(
                        start.plusSeconds(310)
                );

        int second =
                detectionService.detectLastCompletedWindow(
                        start.plusSeconds(320)
                );

        assertEquals(1, first);

        assertEquals(0, second);

        assertEquals(

                before + 1,

                counterValue(
                        "aiops.incidents.detected"
                )
        );

        assertEquals(

                timerBefore + 2,

                timerCount(
                        "aiops.detection.duration",
                        "outcome", "success"
                )
        );
    }

    @Test
    void shouldRecordSuccessfulRootCauseAnalysis()
            throws Exception {

        String serviceName =
                uniqueServiceName();

        Instant start =
                Instant.parse(
                        "2036-03-02T00:00:00Z"
                );

        IncidentEntity incident =
                incidentRepository.saveAndFlush(

                        new IncidentEntity(

                                serviceName,

                                "METRICS_RCA_TEST",

                                "Synthetic incident",

                                "RCA metrics verification",

                                IncidentSeverity.HIGH,

                                1,

                                start,

                                start.plusSeconds(300)
                        )
                );

        logRepository.saveAndFlush(
                log(serviceName, start)
        );

        double before =
                counterValue(
                        "aiops.rca.requests",
                        "outcome", "candidates_found"
                );

        long timerBefore =
                timerCount(
                        "aiops.rca.duration",
                        "outcome", "candidates_found"
                );

        mockMvc.perform(

                        get(
                                "/api/v1/incidents/{id}/root-cause-analysis",
                                incident.getId()
                        )
                )

                .andExpect(
                        status().isOk()
                )

                .andExpect(
                        jsonPath("$.analysis.status")
                                .value("CANDIDATES_FOUND")
                );

        assertEquals(

                before + 1,

                counterValue(
                        "aiops.rca.requests",
                        "outcome", "candidates_found"
                )
        );

        assertEquals(

                timerBefore + 1,

                timerCount(
                        "aiops.rca.duration",
                        "outcome", "candidates_found"
                )
        );
    }

    @Test
    void shouldRecordUnknownIncidentRcaOutcome()
            throws Exception {

        double before =
                counterValue(
                        "aiops.rca.requests",
                        "outcome", "not_found"
                );

        mockMvc.perform(

                        get(
                                "/api/v1/incidents/{id}/root-cause-analysis",
                                UUID.randomUUID()
                        )
                )

                .andExpect(
                        status().isNotFound()
                );

        assertEquals(

                before + 1,

                counterValue(
                        "aiops.rca.requests",
                        "outcome", "not_found"
                )
        );
    }

    @Test
    void shouldRecordMlRunOutcomeCounters() {

        double createdBefore =
                counterValue(
                        "aiops.ml.incidents",
                        "outcome", "created"
                );

        double duplicatesBefore =
                counterValue(
                        "aiops.ml.incidents",
                        "outcome", "duplicate"
                );

        double failedBefore =
                counterValue(
                        "aiops.ml.incidents",
                        "outcome", "failed"
                );

        Instant start =
                Instant.parse(
                        "2036-03-01T00:00:00Z"
                );

        metrics.recordMlRun(

                new MlIncidentModels.RunSummary(

                        start,

                        start.plusSeconds(300),

                        2,

                        3,

                        4,

                        1,

                        1,

                        2,

                        false
                )
        );

        assertEquals(

                createdBefore + 2,

                counterValue(
                        "aiops.ml.incidents",
                        "outcome", "created"
                )
        );

        assertEquals(

                duplicatesBefore + 3,

                counterValue(
                        "aiops.ml.incidents",
                        "outcome", "duplicate"
                )
        );

        assertEquals(

                failedBefore + 2,

                counterValue(
                        "aiops.ml.incidents",
                        "outcome", "failed"
                )
        );
    }

    private void ingest(
            String serviceName
    ) throws Exception {

        mockMvc.perform(

                        post("/api/v1/logs")

                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )

                                .content(
                                        """
                                        {
                                          "serviceName": "%s",
                                          "level": "ERROR",
                                          "message": "Database connection refused",
                                          "timestamp": "2026-12-06T00:00:00Z"
                                        }
                                        """.formatted(serviceName)
                                )
                )

                .andExpect(
                        status().isCreated()
                );
    }

    private LogEventEntity log(
            String serviceName,
            Instant timestamp
    ) {

        return new LogEventEntity(

                UUID.randomUUID(),

                serviceName,

                LogLevel.ERROR,

                "Database connection refused",

                timestamp,

                timestamp.plusSeconds(1)
        );
    }

    private String uniqueServiceName() {

        return "metrics-test-"
                + UUID.randomUUID();
    }

    private double counterValue(
            String name,
            String... tags
    ) {

        var counter =
                registry.find(name)
                        .tags(tags)
                        .counter();

        return counter == null

                ? 0.0

                : counter.count();
    }

    private long timerCount(
            String name,
            String... tags
    ) {

        var timer =
                registry.find(name)
                        .tags(tags)
                        .timer();

        return timer == null

                ? 0

                : timer.count();
    }
}
