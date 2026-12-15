
package com.aiops.incidentplatform.incidents.config;

import com.aiops.incidentplatform.incidents.model.IncidentSeverity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.*;

class IncidentDetectionPropertiesTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withUserConfiguration(
                            IncidentDetectionConfiguration.class
                    );


        
@Test
void shouldOverrideWarningConfiguration() {

    contextRunner.withPropertyValues(
            "aiops.detection.warning-frequency.enabled=true",
            "aiops.detection.warning-frequency.threshold=200",
            "aiops.detection.warning-frequency.window-minutes=10",
            "aiops.detection.warning-frequency.severity=LOW"

    ).run(context -> {

        assertNull(context.getStartupFailure());

        IncidentDetectionProperties properties =
                context.getBean(
                        IncidentDetectionProperties.class
                );

        assertTrue(properties.warningFrequency().enabled());

        assertEquals(
                200,
                properties.warningFrequency().threshold()
        );

        assertEquals(
                10,
                properties.warningFrequency().windowMinutes()
        );

        assertEquals(
                IncidentSeverity.LOW,
                properties.warningFrequency().severity()
        );
    });
}

@ParameterizedTest
@ValueSource(strings = {
        "threshold=0",
        "threshold=1000001",
        "window-minutes=0",
        "window-minutes=61",
        "severity=INVALID"
})
void shouldRejectInvalidWarningConfiguration(
        String property) {

    contextRunner.withPropertyValues(
            "aiops.detection.warning-frequency."
                    + property

    ).run(context -> {

        assertNotNull(context.getStartupFailure());
    });
}
          

    @Test
    void shouldLoadDefaultDetectionConfiguration() {

        contextRunner.run(context -> {

            assertNull(context.getStartupFailure());

            IncidentDetectionProperties properties =
                    context.getBean(
                            IncidentDetectionProperties.class
                    );

            assertTrue(properties.enabled());

            assertEquals(
                    50,
                    properties.errorFrequency().threshold()
            );

            assertEquals(
                    5,
                    properties.errorFrequency().windowMinutes()
            );

            assertEquals(
                    IncidentSeverity.HIGH,
                    properties.errorFrequency().severity()
            );
        });
    }

    @Test
    void shouldOverrideDefaultConfiguration() {

        contextRunner.withPropertyValues(
                "aiops.detection.enabled=false",
                "aiops.detection.error-frequency.threshold=100",
                "aiops.detection.error-frequency.window-minutes=10",
                "aiops.detection.error-frequency.severity=CRITICAL"

        ).run(context -> {

            assertNull(context.getStartupFailure());

            IncidentDetectionProperties properties =
                    context.getBean(
                            IncidentDetectionProperties.class
                    );

            assertFalse(properties.enabled());

            assertEquals(
                    100,
                    properties.errorFrequency().threshold()
            );

            assertEquals(
                    10,
                    properties.errorFrequency().windowMinutes()
            );

            assertEquals(
                    IncidentSeverity.CRITICAL,
                    properties.errorFrequency().severity()
            );

            assertFalse(properties.warningFrequency().enabled());

assertEquals(
        100,
        properties.warningFrequency().threshold()
);

assertEquals(
        5,
        properties.warningFrequency().windowMinutes()
);

assertEquals(
        IncidentSeverity.MEDIUM,
        properties.warningFrequency().severity()
);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "threshold=0",
            "threshold=1000001",
            "window-minutes=0",
            "window-minutes=61",
            "severity=INVALID"
    })
    void shouldRejectInvalidConfiguration(String property) {

        contextRunner.withPropertyValues(
                "aiops.detection.error-frequency." + property

        ).run(context -> {

            assertNotNull(context.getStartupFailure());
        });
    }
}
