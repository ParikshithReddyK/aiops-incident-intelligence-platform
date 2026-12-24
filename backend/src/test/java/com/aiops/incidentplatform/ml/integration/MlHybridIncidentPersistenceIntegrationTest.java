package com.aiops.incidentplatform.ml.integration;

import com.aiops.incidentplatform.config.PostgresTestConfiguration;
import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.repository.IncidentRepository;
import com.aiops.incidentplatform.ml.analysis.MlAnalysisModels;
import com.aiops.incidentplatform.ml.analysis.MlAnomalyAnalysisService;
import com.aiops.incidentplatform.ml.analysis.MlHybridAssessmentService;
import com.aiops.incidentplatform.ml.analysis.MlHybridModels;
import com.aiops.incidentplatform.ml.client.MlServiceClient;
import com.aiops.incidentplatform.ml.config.MlHybridProperties;
import com.aiops.incidentplatform.ml.dto.MlApi;
import com.aiops.incidentplatform.ml.dto.MlModelApi;
import com.aiops.incidentplatform.ml.exception.MlServiceException;
import com.aiops.incidentplatform.ml.incident.MlIncidentDetectionService;
import com.aiops.incidentplatform.ml.incident.MlIncidentModels;
import com.aiops.incidentplatform.ml.incident.MlIncidentService;
import com.aiops.incidentplatform.ml.incident.MlIncidentStore;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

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
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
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
class MlHybridIncidentPersistenceIntegrationTest {

    private static final Instant START =
            Instant.parse("2026-12-24T10:00:00Z");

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
    private MockMvc mockMvc;

    @Autowired
    private DataSource dataSource;

    private final List<String> createdServices =
            new ArrayList<>();

    @AfterEach
    void cleanUp() {

        JdbcClient jdbc =
                JdbcClient.create(dataSource);

        for (String serviceName : createdServices) {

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
    void shouldPersistModelOnlyIncidentWithoutHistory()
            throws Exception {

        String name = uniqueService();

        MlAnalysisModels.ServiceResult result =
                hybridResult(
                        name,
                        MlHybridProperties.Mode.HYBRID,
                        false,
                        true,
                        false,
                        false
                );

        MlIncidentModels.WriteResult write =
                service.persistHybridIfAnomalous(
                        result,
                        DETECTED
                );

        assertEquals(
                MlIncidentModels.WriteOutcome.CREATED,
                write.outcome()
        );

        UUID id = write.incidentId();

        var incident =
                incidentRepository.findById(id)
                        .orElseThrow();

        assertEquals(
                IncidentSeverity.MEDIUM,
                incident.getSeverity()
        );

        assertEquals(
                MlIncidentStore.RULE_CODE,
                incident.getRuleCode()
        );

        assertTrue(
                service.findEvidence(id).isEmpty()
        );

        var evidence =
                service.findHybridEvidence(id)
                        .orElseThrow()
                        .evidence();

        assertEquals(
                MlHybridModels.Trigger.MODEL,
                evidence.trigger()
        );

        assertNull(
                evidence.statisticalAssessment()
        );

        assertEquals(
                MlHybridModels.DetectorStatus.INSUFFICIENT_DATA,
                evidence.statisticalStatus()
        );

        assertEquals(
                "1.0",
                evidence.model().prediction()
                        .modelVersion()
        );

        assertEquals(
                0.68,
                evidence.model().prediction()
                        .anomalyScore(),
                1e-12
        );

        mockMvc.perform(
                        get(
                                "/api/v1/incidents/{id}/hybrid-evidence",
                                id
                        )
                )

                .andExpect(status().isOk())

                .andExpect(
                        jsonPath("$.evidence.trigger")
                                .value("MODEL")
                )

                .andExpect(
                        jsonPath(
                                "$.evidence.model.prediction.modelVersion"
                        ).value("1.0")
                )

                .andExpect(
                        jsonPath(
                                "$.evidence.model.prediction.isAnomaly"
                        ).value(true)
                );

        mockMvc.perform(
                        get(
                                "/api/v1/incidents/{id}/anomaly-evidence",
                                id
                        )
                )
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldPersistBothEvidenceTypes()
            throws Exception {

        String name = uniqueService();

        MlIncidentModels.WriteResult write =
                service.persistHybridIfAnomalous(
                        hybridResult(
                                name,
                                MlHybridProperties.Mode.HYBRID,
                                true,
                                true,
                                true,
                                false
                        ),
                        DETECTED
                );

        UUID id = write.incidentId();

        assertEquals(
                MlIncidentModels.WriteOutcome.CREATED,
                write.outcome()
        );

        assertEquals(
                IncidentSeverity.CRITICAL,
                incidentRepository.findById(id)
                        .orElseThrow()
                        .getSeverity()
        );

        assertTrue(
                service.findEvidence(id).isPresent()
        );

        assertEquals(
                MlHybridModels.Trigger.BOTH,
                service.findHybridEvidence(id)
                        .orElseThrow()
                        .evidence()
                        .trigger()
        );

        assertEquals(
                1L,
                countIncidents(name)
        );

        mockMvc.perform(
                        get(
                                "/api/v1/incidents/{id}/anomaly-evidence",
                                id
                        )
                )

                .andExpect(status().isOk())

                .andExpect(
                        jsonPath("$.algorithm")
                                .value("statistical-zscore-v1")
                );

        mockMvc.perform(
                        get(
                                "/api/v1/incidents/{id}/hybrid-evidence",
                                id
                        )
                )

                .andExpect(status().isOk())

                .andExpect(
                        jsonPath("$.evidence.trigger")
                                .value("BOTH")
                );
    }

    @Test
    void shouldNotPersistModelOnlyAnomalyInShadowMode() {

        String name = uniqueService();

        MlIncidentModels.WriteResult write =
                service.persistHybridIfAnomalous(
                        hybridResult(
                                name,
                                MlHybridProperties.Mode.SHADOW,
                                false,
                                true,
                                true,
                                false
                        ),
                        DETECTED
                );

        assertEquals(
                MlIncidentModels.WriteOutcome.NOT_FLAGGED,
                write.outcome()
        );

        assertEquals(
                0L,
                countIncidents(name)
        );
    }

    @Test
    void shouldPersistStatisticalIncidentWithShadowEvidence() {

        String name = uniqueService();

        MlIncidentModels.WriteResult write =
                service.persistHybridIfAnomalous(
                        hybridResult(
                                name,
                                MlHybridProperties.Mode.SHADOW,
                                true,
                                true,
                                true,
                                false
                        ),
                        DETECTED
                );

        UUID id = write.incidentId();

        var evidence =
                service.findHybridEvidence(id)
                        .orElseThrow()
                        .evidence();

        assertEquals(
                MlHybridProperties.Mode.SHADOW,
                evidence.mode()
        );

        assertEquals(
                MlHybridModels.Trigger.STATISTICAL,
                evidence.trigger()
        );

        assertTrue(
                evidence.model().prediction()
                        .isAnomaly()
        );

        assertTrue(
                service.findEvidence(id)
                        .isPresent()
        );
    }

    @Test
    void shouldDeduplicateRepeatedHybridAssessment() {

        String name = uniqueService();

        MlAnalysisModels.ServiceResult result =
                hybridResult(
                        name,
                        MlHybridProperties.Mode.HYBRID,
                        true,
                        true,
                        true,
                        false
                );

        MlIncidentModels.WriteResult first =
                service.persistHybridIfAnomalous(
                        result,
                        DETECTED
                );

        MlIncidentModels.WriteResult repeated =
                service.persistHybridIfAnomalous(
                        result,
                        DETECTED.plusSeconds(30)
                );

        assertEquals(
                MlIncidentModels.WriteOutcome.CREATED,
                first.outcome()
        );

        assertEquals(
                MlIncidentModels.WriteOutcome.DUPLICATE,
                repeated.outcome()
        );

        assertEquals(1L, countIncidents(name));
    }

    @Test
    void shouldDeduplicateAcrossDetectionModes() {

        String name = uniqueService();

        MlAnalysisModels.ServiceResult hybrid =
                hybridResult(
                        name,
                        MlHybridProperties.Mode.HYBRID,
                        true,
                        true,
                        true,
                        false
                );

        MlIncidentModels.WriteResult first =
                service.persistIfAnomalous(
                        hybrid.assessment(),
                        DETECTED
                );

        MlIncidentModels.WriteResult repeated =
                service.persistHybridIfAnomalous(
                        hybrid,
                        DETECTED.plusSeconds(30)
                );

        assertEquals(
                MlIncidentModels.WriteOutcome.CREATED,
                first.outcome()
        );

        assertEquals(
                MlIncidentModels.WriteOutcome.DUPLICATE,
                repeated.outcome()
        );

        assertEquals(
                1L,
                countIncidents(name)
        );

        assertTrue(
                service.findEvidence(
                        first.incidentId()
                ).isPresent()
        );

        assertTrue(
                service.findHybridEvidence(
                        first.incidentId()
                ).isEmpty()
        );
    }

    @Test
    void shouldPersistStatisticalAnomalyWhenModelUnavailable() {

        String name = uniqueService();

        MlIncidentModels.WriteResult write =
                service.persistHybridIfAnomalous(
                        hybridResult(
                                name,
                                MlHybridProperties.Mode.HYBRID,
                                true,
                                false,
                                true,
                                true
                        ),
                        DETECTED
                );

        assertEquals(
                MlIncidentModels.WriteOutcome.CREATED,
                write.outcome()
        );

        var evidence =
                service.findHybridEvidence(
                        write.incidentId()
                ).orElseThrow()
                        .evidence();

        assertEquals(
                MlHybridModels.Trigger.STATISTICAL,
                evidence.trigger()
        );

        assertEquals(
                MlHybridModels.DetectorStatus.UNAVAILABLE,
                evidence.model().status()
        );

        assertNull(
                evidence.model().prediction()
        );
    }

    @Test
    void shouldRollBackIncidentWhenHybridEvidenceIsInvalid() {

        String name = uniqueService();

        assertThrows(
                DataAccessException.class,

                () -> store.insertHybridAnomaly(
                        UUID.randomUUID(),
                        name,
                        "Synthetic incident",
                        "Invalid evidence payload",
                        IncidentSeverity.MEDIUM,
                        20,
                        START,
                        END,
                        DETECTED,
                        "hybrid-anomaly-assessment-v1",
                        "{}"
                )
        );

        assertEquals(
                0L,
                countIncidents(name)
        );
    }

    @Test
    void shouldReturnNotFoundForMissingHybridEvidence()
            throws Exception {

        mockMvc.perform(
                        get(
                                "/api/v1/incidents/{id}/hybrid-evidence",
                                UUID.randomUUID()
                        )
                )
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldGenerateModelIncidentThroughDetectionService() {

        String name = uniqueService();

        MlAnalysisModels.ServiceResult result =
                hybridResult(
                        name,
                        MlHybridProperties.Mode.HYBRID,
                        false,
                        true,
                        false,
                        false
                );

        MlAnomalyAnalysisService analysis =
                mock(MlAnomalyAnalysisService.class);

        when(
                analysis.analyzeLastCompletedWindow(
                        DETECTED
                )
        ).thenReturn(
                new MlAnalysisModels.RunResult(
                        START,
                        END,
                        false,
                        List.of(result)
                )
        );

        MlIncidentDetectionService detector =
                new MlIncidentDetectionService(
                        analysis,
                        service
                );

        MlIncidentModels.RunSummary summary =
                detector.detectLastCompletedWindow(
                        DETECTED
                );

        assertEquals(1, summary.created());
        assertEquals(0, summary.failed());
        assertEquals(0, summary.skipped());

        assertEquals(
                1L,
                countIncidents(name)
        );

        MlIncidentModels.RunSummary repeated =
                detector.detectLastCompletedWindow(
                        DETECTED
                );

        assertEquals(
                1,
                repeated.duplicates()
        );
    }

    @Test
    void shouldNotCreateIncidentForInconclusiveAssessment() {

        String name = uniqueService();

        MlAnalysisModels.ServiceResult result =
                hybridResult(
                        name,
                        MlHybridProperties.Mode.HYBRID,
                        false,
                        false,
                        true,
                        true
                );

        MlAnomalyAnalysisService analysis =
                mock(MlAnomalyAnalysisService.class);

        when(
                analysis.analyzeLastCompletedWindow(
                        DETECTED
                )
        ).thenReturn(
                new MlAnalysisModels.RunResult(
                        START,
                        END,
                        false,
                        List.of(result)
                )
        );

        MlIncidentModels.RunSummary summary =
                new MlIncidentDetectionService(
                        analysis,
                        service
                ).detectLastCompletedWindow(
                        DETECTED
                );

        assertEquals(0, summary.created());
        assertEquals(1, summary.failed());
        assertEquals(0, summary.notFlagged());
        assertEquals(0L, countIncidents(name));
    }

    private MlAnalysisModels.ServiceResult hybridResult(
            String name,
            MlHybridProperties.Mode mode,
            boolean statisticalAnomaly,
            boolean modelAnomaly,
            boolean historicalLogs,
            boolean modelUnavailable
    ) {

        int errors =
                statisticalAnomaly ? 10 : 2;

        MlApi.FeatureVector current =
                new MlApi.FeatureVector(
                        name,
                        START,
                        END,
                        300.0,
                        20,
                        errors,
                        1,
                        errors / 20.0,
                        0.05,
                        4.0,
                        3,
                        Map.of(
                                "TRACE", 0,
                                "DEBUG", 0,
                                "INFO", 19 - errors,
                                "WARN", 1,
                                "ERROR", errors
                        )
                );

        MlAnalysisModels.ServiceResult statistical;

        if (historicalLogs) {

            MlApi.AnomalyDetectionResponse response =
                    new MlApi.AnomalyDetectionResponse(
                            name,

                            statisticalAnomaly
                                    ? MlApi.AssessmentStatus.ANOMALY_DETECTED
                                    : MlApi.AssessmentStatus.NO_ANOMALY_DETECTED,

                            statisticalAnomaly,
                            true,
                            3.0,
                            current,

                            List.of(
                                    metric(
                                            "errorRate",
                                            current.errorRate(),
                                            statisticalAnomaly
                                    ),
                                    metric(
                                            "warningRate",
                                            0.05,
                                            false
                                    ),
                                    metric(
                                            "logsPerMinute",
                                            4.0,
                                            false
                                    )
                            )
                    );

            statistical =
                    MlAnalysisModels.ServiceResult.assessed(
                            name,
                            response
                    );

        } else {

            statistical =
                    MlAnalysisModels.ServiceResult.skipped(
                            name,
                            MlAnalysisModels.Outcome.INSUFFICIENT_HISTORY
                    );
        }

        MlServiceClient client =
                mock(MlServiceClient.class);

        if (modelUnavailable) {

            when(
                    client.predictAnomaly(current)
            ).thenThrow(
                    MlServiceException.unavailable()
            );

        } else {

            when(
                    client.predictAnomaly(current)
            ).thenReturn(
                    new MlModelApi.PredictionResponse(
                            name,
                            START,
                            END,
                            "IsolationForest",
                            "1.0",
                            "1.0",
                            modelAnomaly ? 0.68 : 0.41,
                            0.5475516268099264,
                            modelAnomaly,
                            Map.of(
                                    "error_rate",
                                    current.errorRate(),
                                    "warning_rate",
                                    current.warningRate(),
                                    "logs_per_minute",
                                    current.logsPerMinute(),
                                    "unique_template_ratio",
                                    0.15
                            )
                    )
            );
        }

        MlHybridModels.Assessment hybrid =
                new MlHybridAssessmentService(
                        client,
                        new MlHybridProperties(mode)
                ).assess(
                        current,
                        statistical
                );

        return statistical.withHybridAssessment(
                hybrid
        );
    }

    private MlApi.MetricAssessment metric(
            String name,
            double value,
            boolean anomalous
    ) {

        double baseline =
                anomalous ? 0.05 : value;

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
                0.05,

                anomalous
                        ? "Meaningful increase"
                        : "No meaningful deviation"
        );
    }

    private String uniqueService() {

        String name =
                "hybrid-test-" + UUID.randomUUID();

        createdServices.add(name);

        return name;
    }

    private long countIncidents(
            String name
    ) {

        return JdbcClient.create(dataSource)

                .sql("""
                        SELECT COUNT(*)
                        FROM incidents
                        WHERE service_name = :name
                        """)

                .param("name", name)

                .query(Long.class)

                .single();
    }
}
