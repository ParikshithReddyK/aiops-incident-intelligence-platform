package com.aiops.incidentplatform.ml.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties(prefix = "aiops.ml.analysis")
public record MlAnalysisProperties(

        @DefaultValue("5")
        int windowMinutes,

        @DefaultValue("5")
        int baselineWindows,

        @DefaultValue("5000")
        int maxLogsPerWindow,

        @DefaultValue("10000")
        int maxLogsPerAnalysis,

        @DefaultValue("25")
        int maxServicesPerRun

) {

    public MlAnalysisProperties {

        requireRange(
                windowMinutes,
                1,
                60,
                "Window minutes"
        );

        requireRange(
                baselineWindows,
                5,
                20,
                "Baseline windows"
        );

        requireRange(
                maxLogsPerWindow,
                1,
                5000,
                "Maximum logs per window"
        );

        requireRange(
                maxLogsPerAnalysis,
                maxLogsPerWindow,
                25000,
                "Maximum logs per analysis"
        );

        requireRange(
                maxServicesPerRun,
                1,
                100,
                "Maximum services per run"
        );
    }

    public Duration windowDuration() {

        return Duration.ofMinutes(
                windowMinutes
        );
    }

    private static void requireRange(
            int value,
            int minimum,
            int maximum,
            String property
    ) {

        if (
                value < minimum
                || value > maximum
        ) {

            throw new IllegalArgumentException(
                    property
                    + " must be between "
                    + minimum
                    + " and "
                    + maximum
            );
        }
    }
}
