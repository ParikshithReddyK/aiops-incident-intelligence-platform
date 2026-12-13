
package com.aiops.incidentplatform.incidents.service;

import com.aiops.incidentplatform.incidents.config.IncidentDetectionProperties;
import com.aiops.incidentplatform.incidents.repository.IncidentRepository;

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

        var rule = properties.errorFrequency();

        long windowSeconds =
                rule.windowMinutes() * 60L;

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
                        windowStart,
                        windowEnd,
                        rule.threshold(),
                        rule.severity().name(),
                        now.truncatedTo(ChronoUnit.MICROS)
                );

        if (createdIncidents > 0) {

            logger.info(
                    "Detected {} incident(s) in window [{}, {})",
                    createdIncidents,
                    windowStart,
                    windowEnd
            );
        }

        return createdIncidents;
    }
}
