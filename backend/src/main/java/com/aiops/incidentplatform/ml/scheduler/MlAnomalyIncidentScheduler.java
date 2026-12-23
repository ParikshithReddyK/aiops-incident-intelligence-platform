package com.aiops.incidentplatform.ml.scheduler;

import com.aiops.incidentplatform.ml.config.MlAnalysisProperties;

import com.aiops.incidentplatform.ml.incident.MlIncidentDetectionService;
import com.aiops.incidentplatform.ml.incident.MlIncidentModels;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

import org.springframework.context.annotation.Configuration;

import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Instant;

@Configuration(proxyBeanMethods = false)
@EnableScheduling

@ConditionalOnProperty(
        prefix = "aiops.ml.analysis",
        name = "scheduling-enabled",
        havingValue = "true"
)

public class MlAnomalyIncidentScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(
                    MlAnomalyIncidentScheduler.class
            );

    private final MlIncidentDetectionService detectionService;

    private final MlAnalysisProperties properties;

    private Instant lastSuccessfulWindowEnd;

    public MlAnomalyIncidentScheduler(

            MlIncidentDetectionService detectionService,

            MlAnalysisProperties properties

    ) {

        this.detectionService = detectionService;

        this.properties = properties;
    }

    @Scheduled(
            initialDelayString =
                    "${aiops.ml.analysis.initial-delay-ms:5000}",

            fixedDelayString =
                    "${aiops.ml.analysis.fixed-delay-ms:30000}"
    )
    public void detectAnomalies() {

        try {

            runAt(
                    Instant.now()
            );

        } catch (RuntimeException exception) {

            log.warn(
                    "Scheduled ML anomaly detection failed: {}",
                    exception.getClass()
                            .getSimpleName()
            );
        }
    }

    public synchronized void runAt(
            Instant now
    ) {

        /*
         * Avoid repeated successful analysis of the
         * same completed window within this instance.
         */
        if (
                lastSuccessfulWindowEnd != null

                && now.isBefore(
                        lastSuccessfulWindowEnd.plus(
                                properties.windowDuration()
                        )
                )
        ) {

            return;
        }

        MlIncidentModels.RunSummary summary =
                detectionService.detectLastCompletedWindow(
                        now
                );

        log.info(
                "ML analysis window [{}, {}): "
                + "created={}, duplicates={}, notFlagged={}, "
                + "skipped={}, limited={}, failed={}, "
                + "serviceLimitExceeded={}",

                summary.windowStart(),
                summary.windowEnd(),

                summary.created(),
                summary.duplicates(),
                summary.notFlagged(),

                summary.skipped(),
                summary.limited(),
                summary.failed(),

                summary.serviceLimitExceeded()
        );

        /*
         * Failed runs can be attempted again until
         * the next completed window becomes available.
         */
        if (summary.failed() == 0) {

            lastSuccessfulWindowEnd =
                    summary.windowEnd();
        }
    }
}
