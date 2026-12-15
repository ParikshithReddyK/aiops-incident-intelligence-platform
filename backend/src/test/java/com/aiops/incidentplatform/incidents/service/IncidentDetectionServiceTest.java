
package com.aiops.incidentplatform.incidents.service;

import com.aiops.incidentplatform.incidents.config.IncidentDetectionProperties;
import com.aiops.incidentplatform.incidents.detection.DetectionRule;
import com.aiops.incidentplatform.incidents.model.IncidentSeverity;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class IncidentDetectionServiceTest {

    private static final Instant NOW =
            Instant.parse("2030-01-01T10:12:00Z");

    @Test
    void shouldExecuteAllEnabledRules() {

        DetectionRule first = mock(DetectionRule.class);
        DetectionRule second = mock(DetectionRule.class);

        when(first.enabled()).thenReturn(true);
        when(second.enabled()).thenReturn(true);

        when(first.evaluate(NOW)).thenReturn(2);
        when(second.evaluate(NOW)).thenReturn(3);

        var service = new IncidentDetectionService(
                properties(true),
                List.of(first, second)
        );

        assertEquals(
                5,
                service.detectLastCompletedWindow(NOW)
        );

        verify(first).evaluate(NOW);
        verify(second).evaluate(NOW);
    }

    @Test
    void shouldSkipDisabledRules() {

        DetectionRule rule = mock(DetectionRule.class);

        when(rule.enabled()).thenReturn(false);

        var service = new IncidentDetectionService(
                properties(true),
                List.of(rule)
        );

        assertEquals(
                0,
                service.detectLastCompletedWindow(NOW)
        );

        verify(rule, never()).evaluate(any());
    }

    @Test
    void shouldSkipAllRulesWhenGloballyDisabled() {

        DetectionRule rule = mock(DetectionRule.class);

        var service = new IncidentDetectionService(
                properties(false),
                List.of(rule)
        );

        assertEquals(
                0,
                service.detectLastCompletedWindow(NOW)
        );

        verifyNoInteractions(rule);
    }

    @Test
    void shouldContinueAfterRuleFailure() {

        DetectionRule failing = mock(DetectionRule.class);
        DetectionRule successful = mock(DetectionRule.class);

        when(failing.enabled()).thenReturn(true);
        when(failing.code()).thenReturn("FAILING_RULE");

        when(failing.evaluate(NOW))
                .thenThrow(
                        new IllegalStateException(
                                "Synthetic failure"
                        )
                );

        when(successful.enabled()).thenReturn(true);
        when(successful.evaluate(NOW)).thenReturn(3);

        var service = new IncidentDetectionService(
                properties(true),
                List.of(failing, successful)
        );

        assertEquals(
                3,
                service.detectLastCompletedWindow(NOW)
        );

        verify(failing).evaluate(NOW);
        verify(successful).evaluate(NOW);
    }

    @Test
    void shouldHandleEmptyRuleRegistry() {

        var service = new IncidentDetectionService(
                properties(true),
                List.of()
        );

        assertEquals(
                0,
                service.detectLastCompletedWindow(NOW)
        );
    }

    private IncidentDetectionProperties properties(
            boolean enabled) {

        return new IncidentDetectionProperties(
                enabled,
                new IncidentDetectionProperties.ErrorFrequency(
                        50,
                        5,
                        IncidentSeverity.HIGH
                ),
                new IncidentDetectionProperties.WarningFrequency(
                        true,
                        100,
                        5,
                        IncidentSeverity.MEDIUM
                )
        );
    }
}
