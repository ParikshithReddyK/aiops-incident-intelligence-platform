package com.aiops.incidentplatform.ml.integration;

import com.aiops.incidentplatform.config.PostgresTestConfiguration;

import com.aiops.incidentplatform.incidents.entity.IncidentEntity;
import com.aiops.incidentplatform.incidents.model.IncidentAction;
import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.model.IncidentStatus;

import com.aiops.incidentplatform.incidents.repository.IncidentRepository;
import com.aiops.incidentplatform.incidents.repository.IncidentHistoryRepository;

import com.aiops.incidentplatform.ml.dto.MlApi;

import com.aiops.incidentplatform.ml.incident.MlIncidentModels;
import com.aiops.incidentplatform.ml.incident.MlIncidentService;
import com.aiops.incidentplatform.ml.incident.MlIncidentStore;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;

import java.time.Instant;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(
        properties = {
                "aiops.detection.scheduling-enabled=false",
                "aiops.ml.analysis.scheduling-enabled=false"
        }
)
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class MlIncidentPersistenceIntegrationTest {

    private static final Instant START =
            Instant.parse(
                    "2026-12-23T10:00:00Z"
            );

    private static final Instant END =
            START.plusSeconds(300);

    private static final Instant DETECTED =
            END.plusSeconds(10);

    @Autowired
    private MlIncidentService service;

    @Autowired
    private MlIncidentStore store;

    @Autowired
    private IncidentRepository incidentRepository;

    @Autowired
    private IncidentHistoryRepository historyRepository;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DataSource dataSource;

    private final List<String> createdServices =
            new ArrayList<>();

    @AfterEach
    void cleanUp() {

        JdbcClient jdbc =
                JdbcClient.create(dataSource);

        for (
                String serviceName
                : createdServices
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
        }
    }

    @Test
    void shouldPersistCriticalIncidentAndEvidence()
            throws Exception {

        String serviceName =
                uniqueService();

        MlIncidentModels.WriteResult result =
                service.persistIfAnomalous(

                        assessment(
                                serviceName,
                                10,
                                1
                        ),

                        DETECTED
                );

        assertEquals(
                MlIncidentModels.WriteOutcome.CREATED,
                result.outcome()
        );

        UUID incidentId =
                result.incidentId();

        IncidentEntity incident =
                incidentRepository.findById(
                        incidentId
                ).orElseThrow();

        assertEquals(
                MlIncidentStore.RULE_CODE,
                incident.getRuleCode()
        );

        assertEquals(
                IncidentSeverity.CRITICAL,
                incident.getSeverity()
        );

        assertEquals(
                IncidentStatus.OPEN,
                incident.getStatus()
        );

        assertEquals(
                20L,
                incident.getEventCount()
        );

        MlIncidentModels.EvidenceResponse evidence =
                service.findEvidence(
                        incidentId
                ).orElseThrow();

        assertTrue(
                evidence.assessment()
                        .isAnomaly()
        );

        assertEquals(
                0.5,
                evidence.assessment()
                        .current()
                        .errorRate(),
                0.00001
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
                        jsonPath("$.algorithm")
                                .value(
                                        "statistical-zscore-v1"
                                )
                )

                .andExpect(
                        jsonPath("$.assessment.isAnomaly")
                                .value(true)
                );

        /*
         * The existing lifecycle history remains
         * dedicated to status transitions.
         */
        assertTrue(
                historyRepository
                        .findAllByIncidentIdOrderByIdAsc(
                                incidentId
                        )
                        .isEmpty()
        );

        mockMvc.perform(
                        patch(
                                "/api/v1/incidents/{id}/acknowledge",
                                incidentId
                        )
                )

                .andExpect(
                        status().is2xxSuccessful()
                );

        mockMvc.perform(
                        patch(
                                "/api/v1/incidents/{id}/resolve",
                                incidentId
                        )
                )

                .andExpect(
                        status().is2xxSuccessful()
                );

        var history =
                historyRepository
                        .findAllByIncidentIdOrderByIdAsc(
                                incidentId
                        );

        assertEquals(
                2,
                history.size()
        );

        assertEquals(
                IncidentAction.ACKNOWLEDGE,
                history.getFirst().getAction()
        );

        assertEquals(
                IncidentAction.RESOLVE,
                history.getLast().getAction()
        );

        assertTrue(
                service.findEvidence(
                        incidentId
                ).isPresent()
        );
    }

    @Test
    void shouldPreventDuplicateIncidents() {

        String serviceName =
                uniqueService();

        MlApi.AnomalyDetectionResponse assessment =
                assessment(
                        serviceName,
                        10,
                        1
                );

        var first =
                service.persistIfAnomalous(
                        assessment,
                        DETECTED
                );

        var second =
                service.persistIfAnomalous(
                        assessment,
                        DETECTED.plusSeconds(30)
                );

        assertEquals(
                MlIncidentModels.WriteOutcome.CREATED,
                first.outcome()
        );

        assertEquals(
                MlIncidentModels.WriteOutcome.DUPLICATE,
                second.outcome()
        );

        assertEquals(
                1L,
                incidentCount(
                        serviceName
                )
        );

        assertTrue(
                service.findEvidence(
                        first.incidentId()
                ).isPresent()
        );
    }

    @Test
    void shouldNotPersistNormalAssessment() {

        String serviceName =
                uniqueService();

        var result =
                service.persistIfAnomalous(

                        assessment(
                                serviceName,
                                1,
                                1
                        ),

                        DETECTED
                );

        assertEquals(
                MlIncidentModels.WriteOutcome.NOT_FLAGGED,
                result.outcome()
        );

        assertEquals(
                0L,
                incidentCount(
                        serviceName
                )
        );
    }

    @ParameterizedTest
    @CsvSource({
            "4,1,HIGH",
            "1,10,MEDIUM"
    })
    void shouldAssignSeverity(
            int errors,
            int warnings,
            IncidentSeverity expected
    ) {

        String serviceName =
                uniqueService();

        var result =
                service.persistIfAnomalous(

                        assessment(
                                serviceName,
                                errors,
                                warnings
                        ),

                        DETECTED
                );

        IncidentEntity incident =
                incidentRepository.findById(
                        result.incidentId()
                ).orElseThrow();

        assertEquals(
                expected,
                incident.getSeverity()
        );
    }

    @Test
    void shouldNotLeaveIncidentWhenEvidenceInsertionFails() {

        String serviceName =
                uniqueService();

        assertThrows(
                DataAccessException.class,

                () -> store.insertAnomaly(
                        UUID.randomUUID(),
                        serviceName,
                        "Synthetic anomaly",
                        "Synthetic rollback test",
                        IncidentSeverity.HIGH,
                        20,
                        START,
                        END,
                        DETECTED,
                        "statistical-zscore-v1",

                        /*
                         * Violates the evidence table
                         * assessment constraint.
                         */
                        "{}"
                )
        );

        assertEquals(
                0L,
                incidentCount(
                        serviceName
                )
        );
    }

    @Test
    void shouldPreventConcurrentDuplicates()
            throws Exception {

        String serviceName =
                uniqueService();

        MlApi.AnomalyDetectionResponse assessment =
                assessment(
                        serviceName,
                        10,
                        1
                );

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        CountDownLatch start =
                new CountDownLatch(1);

        try {

            Future<MlIncidentModels.WriteResult> first =
                    executor.submit(() -> {

                        start.await();

                        return service.persistIfAnomalous(
                                assessment,
                                DETECTED
                        );
                    });

            Future<MlIncidentModels.WriteResult> second =
                    executor.submit(() -> {

                        start.await();

                        return service.persistIfAnomalous(
                                assessment,
                                DETECTED
                        );
                    });

            start.countDown();

            var firstResult =
                    first.get(
                            10,
                            TimeUnit.SECONDS
                    );

            var secondResult =
                    second.get(
                            10,
                            TimeUnit.SECONDS
                    );

            assertEquals(

                    EnumSet.of(
                            MlIncidentModels.WriteOutcome.CREATED,
                            MlIncidentModels.WriteOutcome.DUPLICATE
                    ),

                    EnumSet.of(
                            firstResult.outcome(),
                            secondResult.outcome()
                    )
            );

            assertEquals(
                    1L,
                    incidentCount(
                            serviceName
                    )
            );

        } finally {

            executor.shutdownNow();
        }
    }

    @Test
    void shouldReturnNotFoundForIncidentWithoutEvidence()
            throws Exception {

        String serviceName =
                uniqueService();

        IncidentEntity ordinaryIncident =
                incidentRepository.saveAndFlush(

                        new IncidentEntity(
                                serviceName,
                                "ERROR_FREQUENCY",
                                "Synthetic frequency incident",
                                "Existing rule-based incident",
                                IncidentSeverity.HIGH,
                                5,
                                START,
                                END
                        )
                );

        mockMvc.perform(
                        get(
                                "/api/v1/incidents/{id}/anomaly-evidence",
                                ordinaryIncident.getId()
                        )
                )

                .andExpect(
                        status().isNotFound()
                );
    }

    private long incidentCount(
            String serviceName
    ) {

        return JdbcClient.create(dataSource)

                .sql("""
                        SELECT COUNT(*)
                        FROM incidents
                        WHERE service_name = :serviceName
                        """)

                .param(
                        "serviceName",
                        serviceName
                )

                .query(Long.class)

                .single();
    }

    private String uniqueService() {

        String serviceName =
                "ml-persistence-test-"
                + UUID.randomUUID();

        createdServices.add(
                serviceName
        );

        return serviceName;
    }

    private MlApi.AnomalyDetectionResponse assessment(
            String serviceName,
            int errors,
            int warnings
    ) {

        double errorRate =
                errors / 20.0;

        double warningRate =
                warnings / 20.0;

        boolean errorAnomaly =
                errors > 1;

        boolean warningAnomaly =
                warnings > 1;

        boolean anomalous =
                errorAnomaly || warningAnomaly;

        MlApi.FeatureVector current =
                new MlApi.FeatureVector(
                        serviceName,
                        START,
                        END,
                        300.0,
                        20,
                        errors,
                        warnings,
                        errorRate,
                        warningRate,
                        4.0,
                        3,

                        Map.of(
                                "TRACE", 0,
                                "DEBUG", 0,
                                "INFO", 20 - errors - warnings,
                                "WARN", warnings,
                                "ERROR", errors
                        )
                );

        List<MlApi.MetricAssessment> assessments =
                List.of(

                        metric(
                                "errorRate",
                                errorRate,
                                0.05,
                                0.05,
                                errorAnomaly
                        ),

                        metric(
                                "warningRate",
                                warningRate,
                                0.05,
                                0.05,
                                warningAnomaly
                        ),

                        metric(
                                "logsPerMinute",
                                4.0,
                                4.0,
                                1.0,
                                false
                        )
                );

        return new MlApi.AnomalyDetectionResponse(
                serviceName,

                anomalous
                        ? MlApi.AssessmentStatus.ANOMALY_DETECTED
                        : MlApi.AssessmentStatus.NO_ANOMALY_DETECTED,

                anomalous,

                true,

                3.0,

                current,

                assessments
        );
    }

    private MlApi.MetricAssessment metric(
            String name,
            double value,
            double baseline,
            double minimumIncrease,
            boolean anomalous
    ) {

        return new MlApi.MetricAssessment(
                name,

                anomalous
                        ? MlApi.MetricStatus.ANOMALOUS
                        : MlApi.MetricStatus.NORMAL,

                value,

                5,

                baseline,

                0.0,

                value - baseline,

                null,

                minimumIncrease,

                anomalous
                        ? "Meaningful increase"
                        : "No meaningful deviation"
        );
    }
}
