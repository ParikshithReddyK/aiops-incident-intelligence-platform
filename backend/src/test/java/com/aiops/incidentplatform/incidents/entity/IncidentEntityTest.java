
package com.aiops.incidentplatform.incidents.entity;

import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.model.IncidentStatus;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class IncidentEntityTest {

    @Test
    void shouldCreateIncidentWithOpenStatus() {

        IncidentEntity incident = createIncident();

        assertEquals(
                IncidentStatus.OPEN,
                incident.getStatus()
        );

        assertEquals(
                IncidentSeverity.HIGH,
                incident.getSeverity()
        );

        assertEquals(50L, incident.getEventCount());
        assertNotNull(incident.getDetectedAt());
    }

    @Test
    void shouldAcknowledgeOpenIncident() {

        IncidentEntity incident = createIncident();

        incident.acknowledge();

        assertEquals(
                IncidentStatus.ACKNOWLEDGED,
                incident.getStatus()
        );
    }

    @Test
    void shouldResolveAcknowledgedIncident() {

        IncidentEntity incident = createIncident();

        incident.acknowledge();
        incident.resolve();

        assertEquals(
                IncidentStatus.RESOLVED,
                incident.getStatus()
        );
    }

    @Test
    void shouldRejectResolvingOpenIncident() {

        IncidentEntity incident = createIncident();

        assertThrows(
                IllegalStateException.class,
                incident::resolve
        );
    }

    @Test
    void shouldRejectAcknowledgingResolvedIncident() {

        IncidentEntity incident = createIncident();

        incident.acknowledge();
        incident.resolve();

        assertThrows(
                IllegalStateException.class,
                incident::acknowledge
        );
    }

    private IncidentEntity createIncident() {

        return new IncidentEntity(
                "payment-service",
                "ERROR_FREQUENCY",
                "High error frequency",
                "50 errors detected within five minutes",
                IncidentSeverity.HIGH,
                50L,
                Instant.parse("2026-12-08T10:00:00Z"),
                Instant.parse("2026-12-08T10:05:00Z")
        );
    }
}
