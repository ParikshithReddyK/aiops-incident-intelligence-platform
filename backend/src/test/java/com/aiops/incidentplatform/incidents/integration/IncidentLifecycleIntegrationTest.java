
package com.aiops.incidentplatform.incidents.integration;

import com.aiops.incidentplatform.config.PostgresTestConfiguration;
import com.aiops.incidentplatform.incidents.entity.IncidentEntity;
import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.model.IncidentStatus;
import com.aiops.incidentplatform.incidents.repository.IncidentRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.aiops.incidentplatform.incidents.repository.IncidentHistoryRepository;

@SpringBootTest(properties =
        "aiops.detection.scheduling-enabled=false")
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class IncidentLifecycleIntegrationTest {

    private static final String PATH = "/api/v1/incidents";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
private IncidentHistoryRepository historyRepository;

    @Autowired
    private IncidentRepository repository;

    private UUID incidentId;

    @BeforeEach
    void setUp() {

        IncidentEntity incident = new IncidentEntity(
                "lifecycle-test-" + UUID.randomUUID(),
                "ERROR_FREQUENCY",
                "High error frequency",
                "Synthetic lifecycle test incident",
                IncidentSeverity.HIGH,
                50L,
                Instant.parse("2030-01-01T10:00:00Z"),
                Instant.parse("2030-01-01T10:05:00Z")
        );

        incidentId = repository.saveAndFlush(incident)
                .getId();
    }

    @AfterEach
    void cleanUp() {

        if (incidentId != null) {
            repository.deleteById(incidentId);
        }
    }

    @Test
    void shouldAcknowledgeOpenIncident() throws Exception {

        acknowledge();

        assertPersistedStatus(
                IncidentStatus.ACKNOWLEDGED
        );
    }

    @Test
    void shouldResolveAcknowledgedIncident() throws Exception {

        acknowledge();
        resolve();

        assertPersistedStatus(
                IncidentStatus.RESOLVED
        );

        mockMvc.perform(get(PATH + "/" + incidentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("RESOLVED"));
    }

    @Test
    void shouldRejectResolvingOpenIncident() throws Exception {

        mockMvc.perform(patch(url("resolve")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_INCIDENT_TRANSITION"));

        assertPersistedStatus(IncidentStatus.OPEN);
    }

    @Test
    void shouldRejectDuplicateAcknowledgement()
            throws Exception {

        acknowledge();

        mockMvc.perform(patch(url("acknowledge")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_INCIDENT_TRANSITION"));

        assertPersistedStatus(
                IncidentStatus.ACKNOWLEDGED
        );
    }

    @Test
    void shouldRejectAcknowledgingResolvedIncident()
            throws Exception {

        acknowledge();
        resolve();

        mockMvc.perform(patch(url("acknowledge")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_INCIDENT_TRANSITION"));

        assertPersistedStatus(IncidentStatus.RESOLVED);
    }

    @Test
    void shouldRejectResolvingResolvedIncident()
            throws Exception {

        acknowledge();
        resolve();

        mockMvc.perform(patch(url("resolve")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_INCIDENT_TRANSITION"));

        assertPersistedStatus(IncidentStatus.RESOLVED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"acknowledge", "resolve"})
    void shouldReturnNotFoundForUnknownIncident(
            String action) throws Exception {

        mockMvc.perform(patch(
                        PATH + "/" + UUID.randomUUID()
                                + "/" + action))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code")
                        .value("INCIDENT_NOT_FOUND"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"acknowledge", "resolve"})
    void shouldRejectInvalidUuid(String action)
            throws Exception {

        mockMvc.perform(patch(
                        PATH + "/invalid-id/" + action))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_PARAMETER"));
    }

    @Test
    void shouldPreventConcurrentAcknowledgements()
            throws Exception {

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {

            var first = executor.submit(() -> {

                ready.countDown();

                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                            "Start signal timed out"
                    );
                }

                return mockMvc.perform(
                                patch(url("acknowledge")))
                        .andReturn()
                        .getResponse()
                        .getStatus();
            });

            var second = executor.submit(() -> {

                ready.countDown();

                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                            "Start signal timed out"
                    );
                }

                return mockMvc.perform(
                                patch(url("acknowledge")))
                        .andReturn()
                        .getResponse()
                        .getStatus();
            });

            boolean bothReady;

            try {
                bothReady = ready.await(
                        10, TimeUnit.SECONDS
                );
            } finally {
                start.countDown();
            }

            assertTrue(bothReady);

            int firstStatus = first.get(
                    15, TimeUnit.SECONDS
            );

            int secondStatus = second.get(
                    15, TimeUnit.SECONDS
            );

            List<Integer> statuses =
                    List.of(firstStatus, secondStatus)
                            .stream()
                            .sorted()
                            .toList();

            assertEquals(List.of(200, 409), statuses);
        }

        assertPersistedStatus(
                IncidentStatus.ACKNOWLEDGED
        );

        assertEquals(
        1,
        historyRepository
                .findAllByIncidentIdOrderByIdAsc(
                        incidentId
                ).size()
);
    }

    private void acknowledge() throws Exception {

        mockMvc.perform(patch(url("acknowledge")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("ACKNOWLEDGED"));
    }

    private void resolve() throws Exception {

        mockMvc.perform(patch(url("resolve")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("RESOLVED"));
    }

    private String url(String action) {

        return PATH + "/" + incidentId + "/" + action;
    }

    private void assertPersistedStatus(
            IncidentStatus expected) {

        IncidentEntity incident =
                repository.findById(incidentId)
                        .orElseThrow();

        assertEquals(expected, incident.getStatus());
    }
}
