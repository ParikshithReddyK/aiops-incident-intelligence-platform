package com.aiops.incidentplatform.incidents.integration;

import com.aiops.incidentplatform.config.PostgresTestConfiguration;

import com.aiops.incidentplatform.incidents.entity.IncidentEntity;
import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.model.IncidentStatus;
import com.aiops.incidentplatform.incidents.repository.IncidentRepository;

import com.aiops.incidentplatform.logs.entity.LogEventEntity;
import com.aiops.incidentplatform.logs.model.LogLevel;
import com.aiops.incidentplatform.logs.repository.LogEventRepository;

import org.junit.jupiter.api.Test;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

import org.springframework.jdbc.core.simple.JdbcClient;

import org.springframework.test.web.servlet.MockMvc;

import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(
        properties = {
                "aiops.detection.scheduling-enabled=false",
                "aiops.ml.analysis.scheduling-enabled=false"
        }
)
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Transactional
class RootCauseAnalysisIntegrationTest {

    private static final Instant START =
            Instant.parse(
                    "2036-02-01T00:00:00Z"
            );

    private static final Instant END =
            START.plusSeconds(300);

    private static final String ENDPOINT =
            "/api/v1/incidents/{incidentId}/root-cause-analysis";

    @Autowired
    private IncidentRepository incidentRepository;

    @Autowired
    private LogEventRepository logRepository;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldAnalyzeIncidentUsingRealLogsAndCorrelation()
            throws Exception {

        String serviceName =
                uniqueServiceName();

        String unrelatedService =
                uniqueServiceName();

        IncidentEntity incident =
                createIncident(

                        serviceName,

                        "RCA_REFERENCE_TEST",

                        START,

                        END
                );

        IncidentEntity related =
                createIncident(

                        serviceName,

                        "RCA_RELATED_TEST",

                        END,

                        END.plusSeconds(300)
                );

        createIncident(

                unrelatedService,

                "RCA_UNRELATED_TEST",

                START,

                END
        );

        List<LogEventEntity> logs =
                new ArrayList<>();

        for (int index = 0; index < 5; index++) {

            logs.add(
                    createLog(

                            serviceName,

                            LogLevel.ERROR,

                            "Database connection refused; synthetic-sensitive-marker",

                            START.plusSeconds(index)
                    )
            );
        }

        logs.add(
                createLog(

                        serviceName,

                        LogLevel.ERROR,

                        "Upstream request timed out",

                        START.plusSeconds(10)
                )
        );

        logs.add(
                createLog(

                        unrelatedService,

                        LogLevel.ERROR,

                        "Out of memory",

                        START
                )
        );

        logs.add(
                createLog(

                        serviceName,

                        LogLevel.INFO,

                        "Database connection refused",

                        START
                )
        );

        logs.add(
                createLog(

                        serviceName,

                        LogLevel.ERROR,

                        "Out of memory",

                        START.minusSeconds(1)
                )
        );

        logs.add(
                createLog(

                        serviceName,

                        LogLevel.ERROR,

                        "Out of memory",

                        END
                )
        );

        logs.add(
                createLog(

                        serviceName,

                        LogLevel.ERROR,

                        "Authentication failed",

                        END.plusSeconds(5)
                )
        );

        logRepository.saveAllAndFlush(
                logs
        );

        mockMvc.perform(

                        get(
                                ENDPOINT,
                                incident.getId()
                        )
                )
                .andExpect(
                        status().isOk()
                )
                .andExpect(
                        jsonPath("$.incidentId")
                                .value(
                                        incident.getId().toString()
                                )
                )
                .andExpect(
                        jsonPath("$.serviceName")
                                .value(serviceName)
                )
                .andExpect(
                        jsonPath("$.scope")
                                .value(
                                        "TARGET_SERVICE_INCIDENT_WINDOW"
                                )
                )
                .andExpect(
                        jsonPath("$.logCollectionStatus")
                                .value("COMPLETE")
                )
                .andExpect(
                        jsonPath("$.collectedLogCount")
                                .value(6)
                )
                .andExpect(
                        jsonPath("$.maximumLogSignals")
                                .value(5000)
                )
                .andExpect(
                        jsonPath("$.correlation.correlationType")
                                .value(
                                        "SAME_SERVICE_TEMPORAL_PROXIMITY"
                                )
                )
                .andExpect(
                        jsonPath("$.correlation.totalElements")
                                .value(1)
                )
                .andExpect(
                        jsonPath("$.correlation.content[0].id")
                                .value(
                                        related.getId().toString()
                                )
                )
                .andExpect(
                        jsonPath("$.analysis.status")
                                .value("CANDIDATES_FOUND")
                )
                .andExpect(
                        jsonPath("$.analysis.relatedServices")
                                .isEmpty()
                )
                .andExpect(
                        jsonPath("$.analysis.eligibleLogCount")
                                .value(6)
                )
                .andExpect(
                        jsonPath("$.analysis.matchedLogCount")
                                .value(6)
                )
                .andExpect(
                        jsonPath("$.analysis.totalCandidateCount")
                                .value(2)
                )
                .andExpect(
                        jsonPath("$.analysis.candidates[0].category")
                                .value("DATABASE_CONNECTIVITY")
                )
                .andExpect(
                        jsonPath("$.analysis.candidates[0].score")
                                .value(100)
                )
                .andExpect(
                        jsonPath("$.analysis.candidates[0].supportingLogCount")
                                .value(5)
                )
                .andExpect(
                        jsonPath("$.analysis.candidates[0].evidence[0].indicator")
                                .value(
                                        "database connection refused"
                                )
                )
                .andExpect(
                        jsonPath("$.analysis.candidates[0].investigationSteps")
                                .isNotEmpty()
                )
                .andExpect(
                        jsonPath("$.analysis.candidates[1].category")
                                .value("DEPENDENCY_TIMEOUT")
                )
                .andExpect(
                        content().string(
                                not(
                                        containsString(
                                                "synthetic-sensitive-marker"
                                        )
                                )
                        )
                );

        assertEquals(

                IncidentStatus.OPEN,

                incidentRepository.findById(
                        incident.getId()
                ).orElseThrow()
                        .getStatus()
        );
    }

    @Test
    void shouldReturnInsufficientEvidenceWhenNoIndicatorsMatch()
            throws Exception {

        String serviceName =
                uniqueServiceName();

        IncidentEntity incident =
                createIncident(

                        serviceName,

                        "RCA_UNKNOWN_TEST",

                        START,

                        END
                );

        logRepository.saveAndFlush(

                createLog(

                        serviceName,

                        LogLevel.ERROR,

                        "Unknown operational failure",

                        START
                )
        );

        mockMvc.perform(
                        get(
                                ENDPOINT,
                                incident.getId()
                        )
                )
                .andExpect(
                        status().isOk()
                )
                .andExpect(
                        jsonPath("$.logCollectionStatus")
                                .value("COMPLETE")
                )
                .andExpect(
                        jsonPath("$.analysis.status")
                                .value("INSUFFICIENT_EVIDENCE")
                )
                .andExpect(
                        jsonPath("$.analysis.matchedLogCount")
                                .value(0)
                )
                .andExpect(
                        jsonPath("$.analysis.unmatchedLogCount")
                                .value(1)
                )
                .andExpect(
                        jsonPath("$.analysis.candidates")
                                .isEmpty()
                );
    }

    @Test
    void shouldReturnInsufficientEvidenceWhenNoLogsExist()
            throws Exception {

        IncidentEntity incident =
                createIncident(

                        uniqueServiceName(),

                        "RCA_EMPTY_TEST",

                        START,

                        END
                );

        mockMvc.perform(
                        get(
                                ENDPOINT,
                                incident.getId()
                        )
                )
                .andExpect(
                        status().isOk()
                )
                .andExpect(
                        jsonPath("$.collectedLogCount")
                                .value(0)
                )
                .andExpect(
                        jsonPath("$.analysis.status")
                                .value("INSUFFICIENT_EVIDENCE")
                )
                .andExpect(
                        jsonPath("$.analysis.candidates")
                                .isEmpty()
                );
    }

    @Test
    void shouldReturnNotFoundForUnknownIncident()
            throws Exception {

        mockMvc.perform(

                        get(
                                ENDPOINT,
                                UUID.randomUUID()
                        )
                )
                .andExpect(
                        status().isNotFound()
                );
    }

    @Test
    void shouldRejectInvalidIncidentUuid()
            throws Exception {

        mockMvc.perform(

                        get(
                                ENDPOINT,
                                "not-a-valid-uuid"
                        )
                )
                .andExpect(
                        status().isBadRequest()
                );
    }

    @ParameterizedTest
    @ValueSource(ints = {5000, 5001})
    void shouldEnforceLogCollectionLimit(
            int logCount
    ) throws Exception {

        String serviceName =
                uniqueServiceName();

        IncidentEntity incident =
                createIncident(

                        serviceName,

                        "RCA_LIMIT_TEST",

                        START,

                        END
                );

        insertBulkLogs(
                serviceName,
                logCount
        );

        var response =
                mockMvc.perform(
                                get(
                                        ENDPOINT,
                                        incident.getId()
                                )
                        )
                        .andExpect(
                                status().isOk()
                        )
                        .andExpect(
                                jsonPath("$.collectedLogCount")
                                        .value(logCount)
                        )
                        .andExpect(
                                jsonPath("$.maximumLogSignals")
                                        .value(5000)
                        );

        if (logCount == 5000) {

            response.andExpect(
                            jsonPath("$.logCollectionStatus")
                                    .value("COMPLETE")
                    )
                    .andExpect(
                            jsonPath("$.analysis.status")
                                    .value("CANDIDATES_FOUND")
                    )
                    .andExpect(
                            jsonPath("$.analysis.candidates[0].supportingLogCount")
                                    .value(5000)
                    )
                    .andExpect(
                            jsonPath("$.analysis.candidates[0].score")
                                    .value(100)
                    )
                    .andExpect(
                            jsonPath("$.analysis.candidates[0].evidence.length()")
                                    .value(5)
                    );

        } else {

            response.andExpect(
                            jsonPath("$.logCollectionStatus")
                                    .value("LIMIT_EXCEEDED")
                    )
                    .andExpect(
                            jsonPath("$.analysis")
                                    .doesNotExist()
                    );
        }
    }

    private IncidentEntity createIncident(

            String serviceName,

            String ruleCode,

            Instant windowStart,

            Instant windowEnd

    ) {

        return incidentRepository.saveAndFlush(

                new IncidentEntity(

                        serviceName,

                        ruleCode,

                        "Synthetic RCA incident",

                        "Incident created for integration verification",

                        IncidentSeverity.HIGH,

                        1,

                        windowStart,

                        windowEnd
                )
        );
    }

    private LogEventEntity createLog(

            String serviceName,

            LogLevel level,

            String message,

            Instant timestamp

    ) {

        return new LogEventEntity(

                UUID.randomUUID(),

                serviceName,

                level,

                message,

                timestamp,

                timestamp.plusSeconds(1)
        );
    }

    private void insertBulkLogs(

            String serviceName,

            int count

    ) {

        OffsetDateTime timestamp =
                OffsetDateTime.ofInstant(
                        START,
                        ZoneOffset.UTC
                );

        JdbcClient.create(dataSource)

                .sql("""
                        INSERT INTO log_events (
                            id,
                            service_name,
                            level,
                            message,
                            event_timestamp,
                            received_at
                        )
                        SELECT
                            gen_random_uuid(),
                            :serviceName,
                            'ERROR',
                            'Database connection refused',
                            :eventTime,
                            :eventTime
                        FROM generate_series(1, :logCount)
                        """)

                .param(
                        "serviceName",
                        serviceName
                )

                .param(
                        "eventTime",
                        timestamp
                )

                .param(
                        "logCount",
                        count
                )

                .update();
    }

    private String uniqueServiceName() {

        return "rca-integration-"
                + UUID.randomUUID();
    }
}
