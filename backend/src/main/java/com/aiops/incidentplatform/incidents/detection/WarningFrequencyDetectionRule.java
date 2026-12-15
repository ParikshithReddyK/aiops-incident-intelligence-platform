
package com.aiops.incidentplatform.incidents.detection;

import com.aiops.incidentplatform.incidents.config.IncidentDetectionProperties;
import com.aiops.incidentplatform.logs.model.LogLevel;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@Order(20)
public class WarningFrequencyDetectionRule
        implements DetectionRule {

    private final IncidentDetectionProperties properties;

    private final FrequencyDetectionExecutor executor;

    public WarningFrequencyDetectionRule(
            IncidentDetectionProperties properties,
            FrequencyDetectionExecutor executor) {

        this.properties = properties;
        this.executor = executor;
    }

    @Override
    public String code() {
        return "WARNING_FREQUENCY";
    }

    @Override
    public boolean enabled() {

        return properties.warningFrequency()
                .enabled();
    }

    @Override
    public int evaluate(Instant now) {

        var rule = properties.warningFrequency();

        return executor.execute(
                code(),
                "High warning frequency",
                LogLevel.WARN,
                rule.threshold(),
                rule.windowMinutes(),
                rule.severity(),
                now
        );
    }
}
