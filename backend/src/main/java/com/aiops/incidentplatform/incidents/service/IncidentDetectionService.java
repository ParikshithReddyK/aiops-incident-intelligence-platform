
package com.aiops.incidentplatform.incidents.service;

import com.aiops.incidentplatform.incidents.config.IncidentDetectionProperties;
import com.aiops.incidentplatform.incidents.detection.DetectionRule;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class IncidentDetectionService {

    private static final Logger logger =
            LoggerFactory.getLogger(
                    IncidentDetectionService.class
            );

    private final IncidentDetectionProperties properties;

    private final List<DetectionRule> detectionRules;

    public IncidentDetectionService(
            IncidentDetectionProperties properties,
            List<DetectionRule> detectionRules) {

        this.properties = properties;

        this.detectionRules =
                List.copyOf(detectionRules);
    }

    public int detectLastCompletedWindow(Instant now) {

        if (!properties.enabled()) {
            return 0;
        }

        int totalCreated = 0;

        for (DetectionRule rule : detectionRules) {

            try {

                if (!rule.enabled()) {
                    continue;
                }

                totalCreated += rule.evaluate(now);

            } catch (RuntimeException ex) {

                logger.error(
                        "Detection rule {} failed",
                        rule.code(),
                        ex
                );
            }
        }

        return totalCreated;
    }
}
