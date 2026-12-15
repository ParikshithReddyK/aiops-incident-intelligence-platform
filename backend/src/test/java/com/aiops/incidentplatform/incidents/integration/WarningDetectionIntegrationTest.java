
package com.aiops.incidentplatform.incidents.integration;

import com.aiops.incidentplatform.config.PostgresTestConfiguration;
import com.aiops.incidentplatform.incidents.config.IncidentDetectionProperties;
import com.aiops.incidentplatform.incidents.detection.DetectionRule;
import com.aiops.incidentplatform.incidents.detection.ErrorFrequencyDetectionRule;
import com.aiops.incidentplatform.incidents.detection.WarningFrequencyDetectionRule;
import com.aiops.incidentplatform.incidents.detection.FrequencyDetectionExecutor;
import com.aiops.incidentplatform.incidents.entity.IncidentEntity;
import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.model.IncidentStatus;
import com.aiops.incidentplatform.incidents.repository.IncidentRepository;
import com.aiops.incidentplatform.incidents.service.IncidentDetectionService;
import com.aiops.incidentplatform.logs.entity.LogEventEntity;
import com.aiops.incidentplatform.logs.model.LogLevel;
import com.aiops.incidentplatform.logs.repository.LogEventRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "aiops.detection.enabled=true",
        "aiops.detection.scheduling-enabled=false",
        "aiops.detection.error-frequency.threshold=3",
        "aiops.detection.error-frequency.window-minutes=5",
        "aiops.detection.error-frequency.severity=HIGH",
        "aiops.detection.warning-frequency.enabled=true",
        "aiops.detection.warning-frequency.threshold=3",
        "aiops.detection.warning-frequency.window-minutes=10",
        "aiops.detection.warning-frequency.severity=LOW"
})
@Import(PostgresTestConfiguration.class)
class WarningDetectionIntegrationTest {

    private static final Instant NOW =
            Instant.parse("2030-01-01T10:12:00Z");

    private static final Instant WARNING_START =
            Instant.parse("2030-01-01T10:00:00Z");

    private static final Instant ERROR_START =
            Instant.parse("2030-01-01T10:05:00Z");

    private static final Instant WINDOW_END =
            Instant.parse("2030-01-01T10:10:00Z");

    @Autowired
    private IncidentDetectionService detectionService;

    @Autowired
    private IncidentDetectionProperties properties;

    @Autowired
    private IncidentRepository incidentRepository;

    @Autowired
    private LogEventRepository logRepository;

    @Autowired
    private FrequencyDetectionExecutor frequencyDetectionExecutor;

    private String serviceName;

    @BeforeEach
    void setUp() {

        serviceName =
                "warning-test-" + UUID.randomUUID();
    }

    @AfterEach
    void cleanUp() {

        if (serviceName == null) {
            return;
        }

        incidentRepository.deleteAll(
                incidentRepository.findAll()
                        .stream()
                        .filter(incident ->
                                incident.getServiceName()
                                        .startsWith(serviceName))
                        .toList()
        );

        logRepository.deleteAll(
                logRepository.findAll()
                        .stream()
                        .filter(log ->
                                log.getServiceName()
                                        .startsWith(serviceName))
                        .toList()
        );
    }

    @Test
    void shouldCreateWarningIncidentAtThreshold() {

        createLogs(
                LogLevel.WARN,
                3,
                WARNING_START
        );

        assertEquals(
                1,
                detectionService.detectLastCompletedWindow(NOW)
        );

        IncidentEntity incident =
                findIncident("WARNING_FREQUENCY");

        assertEquals(
                IncidentSeverity.LOW,
                incident.getSeverity()
        );

        assertEquals(
                IncidentStatus.OPEN,
                incident.getStatus()
        );

        assertEquals(
                "High warning frequency",
                incident.getTitle()
        );

        assertEquals(3L, incident.getEventCount());

        assertEquals(
                WARNING_START,
                incident.getWindowStart()
        );

        assertEquals(
                WINDOW_END,
                incident.getWindowEnd()
        );
    }

    @Test
    void shouldNotDetectBelowWarningThreshold() {

        createLogs(
                LogLevel.WARN,
                2,
                WARNING_START
        );

        assertEquals(
                0,
                detectionService.detectLastCompletedWindow(NOW)
        );

        assertTrue(findIncidents().isEmpty());
    }

    @Test
    void shouldDetectBothRulesIndependently() {

        createLogs(
                LogLevel.WARN,
                5,
                WARNING_START
        );

        createLogs(
                LogLevel.ERROR,
                3,
                ERROR_START
        );

        assertEquals(
                2,
                detectionService.detectLastCompletedWindow(NOW)
        );

        IncidentEntity warning =
                findIncident("WARNING_FREQUENCY");

        IncidentEntity error =
                findIncident("ERROR_FREQUENCY");

        assertEquals(5L, warning.getEventCount());
        assertEquals(3L, error.getEventCount());

        assertEquals(
                IncidentSeverity.LOW,
                warning.getSeverity()
        );

        assertEquals(
                IncidentSeverity.HIGH,
                error.getSeverity()
        );

        assertEquals(
                WARNING_START,
                warning.getWindowStart()
        );

        assertEquals(
                ERROR_START,
                error.getWindowStart()
        );

        assertEquals(
                WINDOW_END,
                warning.getWindowEnd()
        );

        assertEquals(
                WINDOW_END,
                error.getWindowEnd()
        );
    }

    @Test
    void shouldRespectWarningWindowBoundaries() {

        createLog(
                LogLevel.WARN,
                WARNING_START.minusSeconds(1)
        );

        createLog(
                LogLevel.WARN,
                WARNING_START
        );

        createLog(
                LogLevel.WARN,
                WARNING_START.plusSeconds(60)
        );

        createLog(
                LogLevel.WARN,
                WINDOW_END.minusSeconds(1)
        );

        createLog(
                LogLevel.WARN,
                WINDOW_END
        );

        assertEquals(
                1,
                detectionService.detectLastCompletedWindow(NOW)
        );

        assertEquals(
                3L,
                findIncident("WARNING_FREQUENCY")
                        .getEventCount()
        );
    }

    @Test
    void shouldIgnoreUnrelatedLogLevels() {

        createLogs(
                LogLevel.WARN,
                2,
                WARNING_START
        );

        createLogs(
                LogLevel.INFO,
                5,
                ERROR_START
        );

        createLogs(
                LogLevel.ERROR,
                2,
                ERROR_START
        );

        assertEquals(
                0,
                detectionService.detectLastCompletedWindow(NOW)
        );

        assertTrue(findIncidents().isEmpty());
    }

    @Test
    void shouldPreventDuplicateWarningIncidents() {

        createLogs(
                LogLevel.WARN,
                3,
                WARNING_START
        );

        assertEquals(
                1,
                detectionService.detectLastCompletedWindow(NOW)
        );

        assertEquals(
                0,
                detectionService.detectLastCompletedWindow(
                        NOW.plusSeconds(30)
                )
        );

        assertEquals(
                1,
                findIncidents().size()
        );
    }

    @Test
    void shouldKeepErrorDetectionWhenWarningsDisabled() {

        createLogs(
                LogLevel.WARN,
                5,
                WARNING_START
        );

        createLogs(
                LogLevel.ERROR,
                3,
                ERROR_START
        );

        var customProperties =
                new IncidentDetectionProperties(
                        true,
                        properties.errorFrequency(),
                        new IncidentDetectionProperties.WarningFrequency(
                                false,
                                3,
                                10,
                                IncidentSeverity.LOW
                        )
                );

        var service =
                createDetectionService(customProperties);

        assertEquals(
                1,
                service.detectLastCompletedWindow(NOW)
        );

        assertEquals(
                1,
                findIncidents().size()
        );

        assertEquals(
                "ERROR_FREQUENCY",
                findIncidents().getFirst().getRuleCode()
        );
    }

    @Test
    void shouldDisableBothRulesGlobally() {

        createLogs(
                LogLevel.WARN,
                5,
                WARNING_START
        );

        createLogs(
                LogLevel.ERROR,
                5,
                ERROR_START
        );

        var disabledProperties =
                new IncidentDetectionProperties(
                        false,
                        properties.errorFrequency(),
                        properties.warningFrequency()
                );

        var service =
                createDetectionService(disabledProperties);

        assertEquals(
                0,
                service.detectLastCompletedWindow(NOW)
        );

        assertTrue(findIncidents().isEmpty());
    }

    @Test
    void shouldContinueWhenOneRuleTransactionFails() {

        createLogs(
                LogLevel.WARN,
                3,
                WARNING_START
        );

        DetectionRule failingRule = new DetectionRule() {

            @Override
            public String code() {
                return "FAILING_TEST_RULE";
            }

            @Override
            public boolean enabled() {
                return true;
            }

            @Override
            public int evaluate(Instant now) {

                return frequencyDetectionExecutor.execute(
                        "X".repeat(101),
                        "Invalid test rule",
                        LogLevel.WARN,
                        3,
                        10,
                        IncidentSeverity.LOW,
                        now
                );
            }
        };

        DetectionRule validRule =
                new WarningFrequencyDetectionRule(
                        properties,
                        frequencyDetectionExecutor
                );

        var service = new IncidentDetectionService(
                properties,
                List.of(failingRule, validRule)
        );

        assertEquals(
                1,
                service.detectLastCompletedWindow(NOW)
        );

        List<IncidentEntity> incidents =
                findIncidents();

        assertEquals(1, incidents.size());

        IncidentEntity incident =
                incidents.getFirst();

        assertEquals(
                "WARNING_FREQUENCY",
                incident.getRuleCode()
        );

        assertEquals(
                IncidentSeverity.LOW,
                incident.getSeverity()
        );

        assertEquals(
                IncidentStatus.OPEN,
                incident.getStatus()
        );

        assertEquals(
                3L,
                incident.getEventCount()
        );
    }

    private IncidentDetectionService createDetectionService(
            IncidentDetectionProperties customProperties) {

        return new IncidentDetectionService(
                customProperties,
                List.of(
                        new ErrorFrequencyDetectionRule(
                                customProperties,
                                frequencyDetectionExecutor
                        ),
                        new WarningFrequencyDetectionRule(
                                customProperties,
                                frequencyDetectionExecutor
                        )
                )
        );
    }

    private void createLogs(
            LogLevel level,
            int count,
            Instant start) {

        for (int i = 0; i < count; i++) {

            createLog(
                    level,
                    start.plusSeconds(i)
            );
        }
    }

    private void createLog(
            LogLevel level,
            Instant timestamp) {

        logRepository.saveAndFlush(
                new LogEventEntity(
                        UUID.randomUUID(),
                        serviceName,
                        level,
                        "Synthetic warning detection event",
                        timestamp,
                        NOW
                )
        );
    }

    private List<IncidentEntity> findIncidents() {

        return incidentRepository.findAll()
                .stream()
                .filter(incident ->
                        serviceName.equals(
                                incident.getServiceName()
                        )
                )
                .toList();
    }

    private IncidentEntity findIncident(String ruleCode) {

        return findIncidents()
                .stream()
                .filter(incident ->
                        ruleCode.equals(
                                incident.getRuleCode()
                        )
                )
                .findFirst()
                .orElseThrow();
    }
}
