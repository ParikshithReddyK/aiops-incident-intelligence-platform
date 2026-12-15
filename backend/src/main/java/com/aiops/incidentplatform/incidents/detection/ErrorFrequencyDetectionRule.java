
package com.aiops.incidentplatform.incidents.detection;

import com.aiops.incidentplatform.incidents.config.IncidentDetectionProperties;
import com.aiops.incidentplatform.logs.model.LogLevel;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@Order(10)
public class ErrorFrequencyDetectionRule
        implements DetectionRule {

    private final IncidentDetectionProperties properties;

    private final FrequencyDetectionExecutor executor;

    public ErrorFrequencyDetectionRule(
            IncidentDetectionProperties properties,
            FrequencyDetectionExecutor executor) {

        this.properties = properties;
        this.executor = executor;
    }

    @Override
    public String code() {
        return "ERROR_FREQUENCY";
    }

    @Override
    public boolean enabled() {
        return true;
    }

    @Override
    public int evaluate(Instant now) {

        var rule = properties.errorFrequency();

        return executor.execute(
                code(),
                "High error frequency",
                LogLevel.ERROR,
                rule.threshold(),
                rule.windowMinutes(),
                rule.severity(),
                now
        );
    }
}
