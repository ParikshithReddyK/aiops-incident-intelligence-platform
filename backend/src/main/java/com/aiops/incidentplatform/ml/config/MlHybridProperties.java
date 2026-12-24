package com.aiops.incidentplatform.ml.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.Objects;

@ConfigurationProperties(prefix = "aiops.ml.hybrid")
public record MlHybridProperties(

        @DefaultValue("STATISTICAL_ONLY")
        Mode mode

) {

    public enum Mode {

        STATISTICAL_ONLY,
        SHADOW,
        HYBRID

    }

    public MlHybridProperties {
        Objects.requireNonNull(
                mode,
                "Hybrid detection mode is required"
        );
    }
}
