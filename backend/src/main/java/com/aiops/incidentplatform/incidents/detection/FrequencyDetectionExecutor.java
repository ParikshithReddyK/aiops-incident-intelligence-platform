
package com.aiops.incidentplatform.incidents.detection;

import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.repository.IncidentRepository;
import com.aiops.incidentplatform.logs.model.LogLevel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Component
public class FrequencyDetectionExecutor {

    private static final Logger logger =
            LoggerFactory.getLogger(
                    FrequencyDetectionExecutor.class
            );

    private final IncidentRepository incidentRepository;

    public FrequencyDetectionExecutor(
            IncidentRepository incidentRepository) {

        this.incidentRepository = incidentRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int execute(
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
