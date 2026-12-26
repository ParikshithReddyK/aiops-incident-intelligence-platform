package com.aiops.incidentplatform.incidents.service;

import com.aiops.incidentplatform.common.metrics.AiopsMetrics;
import com.aiops.incidentplatform.common.metrics.AiopsMetrics.Outcome;

import com.aiops.incidentplatform.incidents.config.IncidentDetectionProperties;
import com.aiops.incidentplatform.incidents.detection.DetectionRule;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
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

    private final AiopsMetrics metrics;

    public IncidentDetectionService(
            IncidentDetectionProperties properties,
            List<DetectionRule> detectionRules
    ) {

        this(
                properties,
                detectionRules,
                AiopsMetrics.disabled()
        );
    }

    @Autowired
    public IncidentDetectionService(
            IncidentDetectionProperties properties,
            List<DetectionRule> detectionRules,
            AiopsMetrics metrics
    ) {

        this.properties = properties;

        this.detectionRules =
                List.copyOf(detectionRules);

        this.metrics = metrics;
    }

    public int detectLastCompletedWindow(
            Instant now
    ) {

        long startedAt =
                System.nanoTime();

        Outcome outcome =
                Outcome.FAILED;

        try {

            if (!properties.enabled()) {

                outcome = Outcome.DISABLED;

                return 0;
            }

            int totalCreated = 0;

            int failedRules = 0;

            for (DetectionRule rule : detectionRules) {

                try {

                    if (!rule.enabled()) {

                        metrics.recordRuleEvaluation(
                                Outcome.DISABLED
                        );

                        continue;
                    }

                    int created =
                            rule.evaluate(now);

                    totalCreated += created;

                    metrics.recordRuleIncidentsCreated(
                            created
                    );

                    metrics.recordRuleEvaluation(
                            Outcome.SUCCESS
                    );

                } catch (RuntimeException exception) {

                    failedRules++;

                    metrics.recordRuleEvaluation(
                            Outcome.FAILED
                    );

                    logger.error(
                            "Detection rule {} failed",
                            rule.code(),
                            exception
                    );
                }
            }

            outcome = failedRules == 0

                    ? Outcome.SUCCESS

                    : Outcome.COMPLETED_WITH_FAILURES;

            return totalCreated;

        } finally {

            metrics.recordDetectionDuration(
                    startedAt,
                    outcome
            );
        }
    }
}
