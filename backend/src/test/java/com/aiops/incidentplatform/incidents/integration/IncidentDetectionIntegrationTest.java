
package com.aiops.incidentplatform.incidents.integration;

import com.aiops.incidentplatform.config.PostgresTestConfiguration;
import com.aiops.incidentplatform.incidents.config.IncidentDetectionProperties;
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
        "aiops.detection.warning-frequency.enabled=false"
})
@Import(PostgresTestConfiguration.class)
class IncidentDetectionIntegrationTest {

    private static final Instant NOW =
            Instant.parse("2030-01-01T10:07:00Z");

    private static final Instant WINDOW_START =
            Instant.parse("2030-01-01T10:00:00Z");

    private static final Instant WINDOW_END =
            Instant.parse("2030-01-01T10:05:00Z");

    @Autowired
    private IncidentDetectionService detectionService;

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
                "detection-test-" + UUID.randomUUID();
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
    void shouldCreateIncidentWhenThresholdIsReached() {

        createErrors(serviceName, 3);

        assertEquals(
                1,
                detectionService.detectLastCompletedWindow(NOW)
        );

        IncidentEntity incident =
                findIncidents(serviceName).getFirst();

        assertEquals(
                IncidentStatus.OPEN,
                incident.getStatus()
        );

        assertEquals(
                IncidentSeverity.HIGH,
                incident.getSeverity()
        );

        assertEquals(
                "ERROR_FREQUENCY",
                incident.getRuleCode()
        );

        assertEquals(3L, incident.getEventCount());

        assertEquals(
                WINDOW_START,
                incident.getWindowStart()
        );

        assertEquals(
                WINDOW_END,
                incident.getWindowEnd()
        );
    }

    @Test
    void shouldCreateIncidentAboveThreshold() {

        createErrors(serviceName, 5);

        assertEquals(
                1,
                detectionService.detectLastCompletedWindow(NOW)
        );

        assertEquals(
                5L,
                findIncidents(serviceName)
                        .getFirst()
                        .getEventCount()
        );
    }

    @Test
    void shouldNotCreateIncidentBelowThreshold() {

        createErrors(serviceName, 2);

        assertEquals(
                0,
                detectionService.detectLastCompletedWindow(NOW)
        );

        assertTrue(
                findIncidents(serviceName).isEmpty()
        );
    }

    @Test
    void shouldIgnoreNonErrorEvents() {

        createErrors(serviceName, 2);

        createLog(
                serviceName,
                LogLevel.WARN,
                WINDOW_START.plusSeconds(60)
        );

        createLog(
                serviceName,
                LogLevel.INFO,
                WINDOW_START.plusSeconds(90)
        );

        assertEquals(
                0,
                detectionService.detectLastCompletedWindow(NOW)
        );

        assertTrue(
                findIncidents(serviceName).isEmpty()
        );
    }

    @Test
    void shouldEvaluateTimeWindowBoundaries() {

        createLog(
                serviceName,
                LogLevel.ERROR,
                WINDOW_START.minusSeconds(1)
        );

        createLog(
                serviceName,
                LogLevel.ERROR,
                WINDOW_START
        );

        createLog(
                serviceName,
                LogLevel.ERROR,
                WINDOW_START.plusSeconds(60)
        );

        createLog(
                serviceName,
                LogLevel.ERROR,
                WINDOW_END.minusSeconds(1)
        );

        createLog(
                serviceName,
                LogLevel.ERROR,
                WINDOW_END
        );

        assertEquals(
                1,
                detectionService.detectLastCompletedWindow(NOW)
        );

        assertEquals(
                3L,
                findIncidents(serviceName)
                        .getFirst()
                        .getEventCount()
        );
    }

    @Test
    void shouldEvaluateEachServiceIndependently() {

        String secondService = serviceName + "-second";
        String thirdService = serviceName + "-third";

        createErrors(serviceName, 3);
        createErrors(secondService, 5);
        createErrors(thirdService, 2);

        assertEquals(
                2,
                detectionService.detectLastCompletedWindow(NOW)
        );

        assertEquals(
                1,
                findIncidents(serviceName).size()
        );

        assertEquals(
                1,
                findIncidents(secondService).size()
        );

        assertTrue(
                findIncidents(thirdService).isEmpty()
        );
    }

    @Test
    void shouldNotCreateDuplicateIncidents() {

        createErrors(serviceName, 3);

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
                findIncidents(serviceName).size()
        );
    }

    @Test
    void shouldNotDetectWhenDisabled() {

        createErrors(serviceName, 5);

        var disabledProperties =
                new IncidentDetectionProperties(
                        false,
                        new IncidentDetectionProperties.ErrorFrequency(
                                3,
                                5,
                                IncidentSeverity.HIGH
                        ),
                        new IncidentDetectionProperties.WarningFrequency(
                                false,
                                100,
                                5,
                                IncidentSeverity.MEDIUM
                        )
                );

        var disabledService =
                createDetectionService(disabledProperties);

        assertEquals(
                0,
                disabledService.detectLastCompletedWindow(NOW)
        );

        assertTrue(
                findIncidents(serviceName).isEmpty()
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

    private void createErrors(
            String service,
            int count) {

        for (int i = 0; i < count; i++) {

            createLog(
                    service,
                    LogLevel.ERROR,
                    WINDOW_START.plusSeconds(i)
            );
        }
    }

    private void createLog(
            String service,
            LogLevel level,
            Instant timestamp) {

        logRepository.saveAndFlush(
                new LogEventEntity(
                        UUID.randomUUID(),
                        service,
                        level,
                        "Synthetic detection test event",
                        timestamp,
                        NOW
                )
        );
    }

    private List<IncidentEntity> findIncidents(
            String service) {

        return incidentRepository.findAll()
                .stream()
                .filter(incident ->
                        service.equals(
                                incident.getServiceName()
                        )
                )
                .toList();
    }
}
