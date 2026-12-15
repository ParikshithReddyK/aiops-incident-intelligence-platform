
package com.aiops.incidentplatform.incidents.config;

import com.aiops.incidentplatform.incidents.model.IncidentSeverity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "aiops.detection")
public record IncidentDetectionProperties(

        @DefaultValue("true")
        boolean enabled,

        @Valid
        @NotNull
        @DefaultValue
        ErrorFrequency errorFrequency,

        @Valid
        @NotNull
        @DefaultValue
        WarningFrequency warningFrequency

) {

    public record ErrorFrequency(

            @Min(1)
            @Max(1000000)
            @DefaultValue("50")
            int threshold,

            @Min(1)
            @Max(60)
            @DefaultValue("5")
            int windowMinutes,

            @NotNull
            @DefaultValue("HIGH")
            IncidentSeverity severity

    ) {
    }

    public record WarningFrequency(

            @DefaultValue("false")
            boolean enabled,

            @Min(1)
            @Max(1000000)
            @DefaultValue("100")
            int threshold,

            @Min(1)
            @Max(60)
            @DefaultValue("5")
            int windowMinutes,

            @NotNull
            @DefaultValue("MEDIUM")
            IncidentSeverity severity

    ) {
    }
}
