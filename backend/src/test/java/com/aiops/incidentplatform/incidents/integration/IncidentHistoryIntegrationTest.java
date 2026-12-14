
package com.aiops.incidentplatform.incidents.integration;

import com.aiops.incidentplatform.config.PostgresTestConfiguration;
import com.aiops.incidentplatform.incidents.entity.IncidentEntity;
import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.model.IncidentStatus;
import com.aiops.incidentplatform.incidents.repository.IncidentRepository;
import com.aiops.incidentplatform.incidents.repository.IncidentHistoryRepository;
import com.aiops.incidentplatform.incidents.service.IncidentService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties =
        "aiops.detection.scheduling-enabled=false")
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class IncidentHistoryIntegrationTest {

    private static final String PATH =
            "/api/v1/incidents";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IncidentRepository incidentRepository;

    @Autowired
    private IncidentHistoryRepository historyRepository;

    @Autowired
    private IncidentService incidentService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private UUID incidentId;

    @BeforeEach
    void setUp() {

        incidentId = createIncident();
    }

    @AfterEach
    void cleanUp() {

        if (incidentId != null) {

            incidentRepository.deleteById(incidentId);
        }
    }

    @Test
    void shouldReturnEmptyHistoryForNewIncident()
            throws Exception {

        mockMvc.perform(get(historyUrl()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void shouldRecordAcknowledgement()
            throws Exception {

        acknowledge();

        mockMvc.perform(get(historyUrl()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].incidentId")
                        .value(incidentId.toString()))
                .andExpect(jsonPath("$[0].action")
                        .value("ACKNOWLEDGE"))
                .andExpect(jsonPath("$[0].previousStatus")
                        .value("OPEN"))
                .andExpect(jsonPath("$[0].newStatus")
                        .value("ACKNOWLEDGED"))
                .andExpect(jsonPath("$[0].transitionedAt")
                        .exists());
    }

    @Test
    void shouldReturnCompleteOrderedHistory()
            throws Exception {

        acknowledge();
        resolve();

        mockMvc.perform(get(historyUrl()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].action")
                        .value("ACKNOWLEDGE"))
                .andExpect(jsonPath("$[0].previousStatus")
                        .value("OPEN"))
                .andExpect(jsonPath("$[0].newStatus")
                        .value("ACKNOWLEDGED"))
                .andExpect(jsonPath("$[1].action")
                        .value("RESOLVE"))
                .andExpect(jsonPath("$[1].previousStatus")
                        .value("ACKNOWLEDGED"))
                .andExpect(jsonPath("$[1].newStatus")
                        .value("RESOLVED"));
    }

    @Test
    void shouldNotRecordInvalidTransitions()
            throws Exception {

        mockMvc.perform(patch(
                        incidentUrl() + "/resolve"))
                .andExpect(status().isConflict());

        assertTrue(historyRepository
                .findAllByIncidentIdOrderByIdAsc(
                        incidentId
                ).isEmpty());

        acknowledge();

        mockMvc.perform(patch(
                        incidentUrl() + "/acknowledge"))
                .andExpect(status().isConflict());

        assertEquals(
                1,
                historyRepository
                        .findAllByIncidentIdOrderByIdAsc(
                                incidentId
                        ).size()
        );
    }

    @Test
    void shouldReturnNotFoundForUnknownIncident()
            throws Exception {

        mockMvc.perform(get(
                        PATH + "/" + UUID.randomUUID()
                                + "/history"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code")
                        .value("INCIDENT_NOT_FOUND"));
    }

    @Test
    void shouldRejectInvalidUuid()
            throws Exception {

        mockMvc.perform(get(
                        PATH + "/invalid-id/history"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_PARAMETER"));
    }

    @Test
    void shouldRollbackStatusAndHistoryTogether() {

        TransactionTemplate transaction =
                new TransactionTemplate(
                        transactionManager
                );

        transaction.executeWithoutResult(status -> {

            incidentService.acknowledgeIncident(
                    incidentId
            );

            assertEquals(
                    1,
                    historyRepository
                            .findAllByIncidentIdOrderByIdAsc(
                                    incidentId
                            ).size()
            );

            status.setRollbackOnly();
        });

        IncidentEntity incident =
                incidentRepository.findById(incidentId)
                        .orElseThrow();

        assertEquals(
                IncidentStatus.OPEN,
                incident.getStatus()
        );

        assertTrue(historyRepository
                .findAllByIncidentIdOrderByIdAsc(
                        incidentId
                ).isEmpty());
    }

    @Test
    void shouldIsolateHistoryBetweenIncidents()
            throws Exception {

        UUID secondIncidentId = createIncident();

        try {

            acknowledge();

            mockMvc.perform(get(
                            PATH + "/" + secondIncidentId
                                    + "/history"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()")
                            .value(0));

        } finally {

            incidentRepository.deleteById(
                    secondIncidentId
            );
        }
    }

    private UUID createIncident() {

        IncidentEntity incident = new IncidentEntity(
                "history-test-" + UUID.randomUUID(),
                "ERROR_FREQUENCY",
                "High error frequency",
                "Synthetic history test incident",
                IncidentSeverity.HIGH,
                50L,
                Instant.parse("2030-01-01T10:00:00Z"),
                Instant.parse("2030-01-01T10:05:00Z")
        );

        return incidentRepository
                .saveAndFlush(incident)
                .getId();
    }

    private void acknowledge() throws Exception {

        mockMvc.perform(patch(
                        incidentUrl() + "/acknowledge"))
                .andExpect(status().isOk());
    }

    private void resolve() throws Exception {

        mockMvc.perform(patch(
                        incidentUrl() + "/resolve"))
                .andExpect(status().isOk());
    }

    private String incidentUrl() {

        return PATH + "/" + incidentId;
    }

    private String historyUrl() {

        return incidentUrl() + "/history";
    }
}
