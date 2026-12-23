package com.aiops.incidentplatform.ml.integration;

import com.aiops.incidentplatform.config.PostgresTestConfiguration;

import com.aiops.incidentplatform.logs.entity.LogEventEntity;
import com.aiops.incidentplatform.logs.model.LogLevel;
import com.aiops.incidentplatform.logs.repository.LogEventRepository;

import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.repository.IncidentRepository;

import com.aiops.incidentplatform.ml.incident.MlIncidentDetectionService;
import com.aiops.incidentplatform.ml.incident.MlIncidentModels;
import com.aiops.incidentplatform.ml.incident.MlIncidentService;
import com.aiops.incidentplatform.ml.incident.MlIncidentStore;

import org.junit.jupiter.api.Test;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.boot.test.context.SpringBootTest;

import org.springframework.context.annotation.Import;

import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;

import java.time.Instant;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
        properties = {
                "aiops.detection.scheduling-enabled=false",
                "aiops.ml.analysis.scheduling-enabled=false"
        }
)
@Import(PostgresTestConfiguration.class)

@EnabledIfEnvironmentVariable(
        named = "AIOPS_ML_LIVE_TEST",
        matches = "true"
)

class MlLivePipelineIntegrationTest {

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

    @Test
    void shouldGenerateIncidentUsingRealPythonService() {

        String serviceName =
                "ml-live-test-"
                + UUID.randomUUID();

        Instant end =
                Instant.parse(
                        "2036-01-01T00:30:00Z"
                );

        Instant oldest =
                end.minusSeconds(1800);

        Instant detectionTime =
                end.plusSeconds(10);

        List<LogEventEntity> events =
                new ArrayList<>();

        for (
                int window = 0;
                window < 6;
                window++
        ) {

            Instant windowStart =
                    oldest.plusSeconds(
                            window * 300L
                    );

            int errors =
                    window == 5
                            ? 10
                            : 1;

            for (
                    int index = 0;
                    index < 20;
                    index++
            ) {

                LogLevel level =
                        index < errors

                                ? LogLevel.ERROR

                                : index == errors
                                    ? LogLevel.WARN
                                    : LogLevel.INFO;

                Instant timestamp =
                        windowStart.plusSeconds(
                                index
                        );

                events.add(
                        new LogEventEntity(
                                UUID.randomUUID(),
                                serviceName,
                                level,
                                "Synthetic live ML event " + level,
                                timestamp,
                                timestamp.plusSeconds(1)
                        )
                );
            }
        }

        JdbcClient jdbc =
                JdbcClient.create(dataSource);

        try {

            logRepository.saveAllAndFlush(
                    events
            );

            MlIncidentModels.RunSummary firstRun =
                    detector.detectLastCompletedWindow(
                            detectionTime
                    );

            assertEquals(
                    1,
                    firstRun.created()
            );

            assertEquals(
                    0,
                    firstRun.failed()
            );

            UUID incidentId =
                    jdbc.sql("""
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

            var incident =
                    incidentRepository.findById(
                            incidentId
                    ).orElseThrow();

            assertEquals(
                    IncidentSeverity.CRITICAL,
                    incident.getSeverity()
            );

            var evidence =
                    incidentService.findEvidence(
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

            MlIncidentModels.RunSummary secondRun =
                    detector.detectLastCompletedWindow(
                            detectionTime.plusSeconds(10)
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

        } finally {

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
}
