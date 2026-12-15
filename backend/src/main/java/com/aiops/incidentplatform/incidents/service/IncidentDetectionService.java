
package com.aiops.incidentplatform.incidents.service;

import com.aiops.incidentplatform.incidents.config.IncidentDetectionProperties;
import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.repository.IncidentRepository;
import com.aiops.incidentplatform.logs.model.LogLevel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class IncidentDetectionService {

    private static final Logger logger =
            LoggerFactory.getLogger(
                    IncidentDetectionService.class
            );

    private final IncidentRepository incidentRepository;

    private final IncidentDetectionProperties properties;

    public IncidentDetectionService(
            IncidentRepository incidentRepository,
            IncidentDetectionProperties properties) {

        this.incidentRepository = incidentRepository;
        this.properties = properties;
    }

    @Transactional
    public int detectLastCompletedWindow(Instant now) {

        if (!properties.enabled()) {
            return 0;
        }

        var errorRule = properties.errorFrequency();

        int createdIncidents = evaluateRule(
                "ERROR_FREQUENCY",
                "High error frequency",
                LogLevel.ERROR,
                errorRule.threshold(),
                errorRule.windowMinutes(),
                errorRule.severity(),
                now
        );

        var warningRule = properties.warningFrequency();

        if (warningRule.enabled()) {

            createdIncidents += evaluateRule(
                    "WARNING_FREQUENCY",
                    "High warning frequency",
                    LogLevel.WARN,
                    warningRule.threshold(),
                    warningRule.windowMinutes(),
                    warningRule.severity(),
                    now
            );
        }

        return createdIncidents;
    }

    private int evaluateRule(
            String ruleCode,
            String title,
            LogLevel logLevel,
            int threshold,
            int windowMinutes,
            IncidentSeverity severity,
            Instant now) {

        long windowSeconds = windowMinutes * 60L;

        long windowEndSeconds =
                Math.floorDiv(
                        now.getEpochSecond(),
                        windowSeconds
                ) * windowSeconds;

        Instant windowEnd =
                Instant.ofEpochSecond(windowEndSeconds);

        Instant windowStart =
                windowEnd.minusSeconds(windowSeconds);

        int createdIncidents =
                incidentRepository.detectAndInsertIncidents(
                        ruleCode,
                        title,
                        logLevel.name(),
                        windowStart,
                        windowEnd,
                        threshold,
                        severity.name(),
                        now.truncatedTo(ChronoUnit.MICROS)
                );

        if (createdIncidents > 0) {

            logger.info(
                    "Rule {} detected {} incident(s) "
                            + "in window [{}, {})",
                    ruleCode,
                    createdIncidents,
                    windowStart,
                    windowEnd
            );
        }

        return createdIncidents;
    }
}
