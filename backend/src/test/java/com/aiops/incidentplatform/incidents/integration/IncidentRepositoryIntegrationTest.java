
package com.aiops.incidentplatform.incidents.integration;

import com.aiops.incidentplatform.config.PostgresTestConfiguration;
import com.aiops.incidentplatform.incidents.entity.IncidentEntity;
import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.model.IncidentStatus;
import com.aiops.incidentplatform.incidents.repository.IncidentRepository;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
@Transactional
class IncidentRepositoryIntegrationTest {

    @Autowired
    private IncidentRepository repository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldPersistAndRetrieveIncident() {

        String serviceName = "incident-test-" + UUID.randomUUID();

        IncidentEntity incident = createIncident(serviceName);

        IncidentEntity saved =
                repository.saveAndFlush(incident);

        UUID id = saved.getId();

        assertNotNull(id);

        entityManager.clear();

        IncidentEntity retrieved = repository.findById(id)
                .orElseThrow();

        assertEquals(serviceName, retrieved.getServiceName());
        assertEquals("ERROR_FREQUENCY", retrieved.getRuleCode());
        assertEquals(IncidentStatus.OPEN, retrieved.getStatus());
        assertEquals(IncidentSeverity.HIGH, retrieved.getSeverity());
        assertEquals(50L, retrieved.getEventCount());
        assertEquals(incident.getWindowStart(),
                retrieved.getWindowStart());
        assertEquals(incident.getWindowEnd(),
                retrieved.getWindowEnd());
    }

    @Test
    void shouldFindExistingDetectionWindow() {

        String serviceName = "incident-test-" + UUID.randomUUID();

        IncidentEntity incident = createIncident(serviceName);

        repository.saveAndFlush(incident);

        assertTrue(
                repository
                    .existsByServiceNameAndRuleCodeAndWindowStartAndWindowEnd(
                        serviceName,
                        incident.getRuleCode(),
                        incident.getWindowStart(),
                        incident.getWindowEnd()
                    )
        );
    }

    @Test
    void shouldPreventDuplicateIncidentForSameWindow() {

        String serviceName = "incident-test-" + UUID.randomUUID();

        repository.saveAndFlush(
                createIncident(serviceName)
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(
                        createIncident(serviceName)
                )
        );
    }

    private IncidentEntity createIncident(String serviceName) {

        return new IncidentEntity(
                serviceName,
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
