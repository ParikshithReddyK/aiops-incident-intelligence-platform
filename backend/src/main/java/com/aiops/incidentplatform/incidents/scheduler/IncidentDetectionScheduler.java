
package com.aiops.incidentplatform.incidents.scheduler;

import com.aiops.incidentplatform.incidents.service.IncidentDetectionService;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Instant;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(
        prefix = "aiops.detection",
        name = "scheduling-enabled",
        havingValue = "true"
)
public class IncidentDetectionScheduler {

    private final IncidentDetectionService detectionService;

    public IncidentDetectionScheduler(
            IncidentDetectionService detectionService) {

        this.detectionService = detectionService;
    }

    @Scheduled(
            initialDelay = 5000,
            fixedDelay = 30000
    )
    public void detectIncidents() {

        detectionService.detectLastCompletedWindow(
                Instant.now()
        );
    }
}
