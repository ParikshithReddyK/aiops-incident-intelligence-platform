
package com.aiops.incidentplatform.incidents.integration;

import com.aiops.incidentplatform.config.PostgresTestConfiguration;
import com.aiops.incidentplatform.incidents.entity.IncidentEntity;
import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.repository.IncidentRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties =
        "aiops.detection.scheduling-enabled=false")
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Transactional
class IncidentCorrelationIntegrationTest {

    private static final String PATH =
            "/api/v1/incidents";

    private static final Instant REFERENCE_START =
            Instant.parse("2030-01-01T10:00:00Z");

    private static final Instant REFERENCE_END =
            Instant.parse("2030-01-01T10:05:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IncidentRepository repository;

    private UUID referenceIncidentId;

    private String serviceName;

    @BeforeEach
    void setUp() {

        serviceName =
                "correlation-test-" + UUID.randomUUID();

        referenceIncidentId = createIncident(
                serviceName,
                "ERROR_FREQUENCY",
                IncidentSeverity.HIGH,
                REFERENCE_START,
                REFERENCE_END
        );
    }

    @Test
    void shouldCorrelateSameServiceWithinTimeGap()
            throws Exception {

        UUID earlierIncidentId = createIncident(
                serviceName,
                "WARNING_FREQUENCY",
                IncidentSeverity.MEDIUM,
                REFERENCE_START.minusSeconds(900),
                REFERENCE_START.minusSeconds(600)
        );

        UUID overlappingIncidentId = createIncident(
                serviceName,
                "ERROR_FREQUENCY",
                IncidentSeverity.HIGH,
                REFERENCE_START.plusSeconds(120),
                REFERENCE_END.plusSeconds(120)
        );

        UUID laterIncidentId = createIncident(
                serviceName,
                "WARNING_FREQUENCY",
                IncidentSeverity.MEDIUM,
                REFERENCE_END.plusSeconds(600),
                REFERENCE_END.plusSeconds(900)
        );

        // Historical resolved incidents remain
        // eligible for correlation.

        IncidentEntity earlierIncident =
                repository.findById(earlierIncidentId)
                        .orElseThrow();

        earlierIncident.acknowledge();
        earlierIncident.resolve();

        repository.saveAndFlush(earlierIncident);

        // One second outside the allowed gap.

        createIncident(
                serviceName,
                "ERROR_FREQUENCY",
                IncidentSeverity.HIGH,
                REFERENCE_END.plusSeconds(601),
                REFERENCE_END.plusSeconds(901)
        );

        // Different service with an identical window.

        createIncident(
                serviceName + "-other",
                "ERROR_FREQUENCY",
                IncidentSeverity.HIGH,
                REFERENCE_START,
                REFERENCE_END
        );

        mockMvc.perform(get(relatedUrl()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidentId")
                        .value(referenceIncidentId.toString()))
                .andExpect(jsonPath("$.serviceName")
                        .value(serviceName))
                .andExpect(jsonPath("$.maxGapMinutes")
                        .value(10))
                .andExpect(jsonPath("$.correlationType")
                        .value(
                                "SAME_SERVICE_TEMPORAL_PROXIMITY"
                        ))
                .andExpect(jsonPath("$.totalElements")
                        .value(3))
                .andExpect(jsonPath("$.content.length()")
                        .value(3))
                .andExpect(jsonPath("$.content[0].id")
                        .value(earlierIncidentId.toString()))
                .andExpect(jsonPath("$.content[0].status")
                        .value("RESOLVED"))
                .andExpect(jsonPath("$.content[1].id")
                        .value(overlappingIncidentId.toString()))
                .andExpect(jsonPath("$.content[2].id")
                        .value(laterIncidentId.toString()));
    }

    @Test
    void shouldSupportZeroGap()
            throws Exception {

        UUID overlappingIncidentId = createIncident(
                serviceName,
                "WARNING_FREQUENCY",
                IncidentSeverity.MEDIUM,
                REFERENCE_START.plusSeconds(60),
                REFERENCE_END.plusSeconds(60)
        );

        UUID adjacentIncidentId = createIncident(
                serviceName,
                "ERROR_FREQUENCY",
                IncidentSeverity.HIGH,
                REFERENCE_END,
                REFERENCE_END.plusSeconds(300)
        );

        createIncident(
                serviceName,
                "WARNING_FREQUENCY",
                IncidentSeverity.MEDIUM,
                REFERENCE_END.plusSeconds(1),
                REFERENCE_END.plusSeconds(301)
        );

        mockMvc.perform(get(relatedUrl())
                        .param("maxGapMinutes", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements")
                        .value(2))
                .andExpect(jsonPath("$.content[0].id")
                        .value(overlappingIncidentId.toString()))
                .andExpect(jsonPath("$.content[1].id")
                        .value(adjacentIncidentId.toString()));
    }

    @Test
    void shouldSupportPagination()
            throws Exception {

        UUID firstId = createIncident(
                serviceName,
                "WARNING_FREQUENCY",
                IncidentSeverity.MEDIUM,
                REFERENCE_START.minusSeconds(300),
                REFERENCE_START
        );

        UUID secondId = createIncident(
                serviceName,
                "ERROR_FREQUENCY",
                IncidentSeverity.HIGH,
                REFERENCE_START.plusSeconds(300),
                REFERENCE_END.plusSeconds(300)
        );

        UUID thirdId = createIncident(
                serviceName,
                "WARNING_FREQUENCY",
                IncidentSeverity.MEDIUM,
                REFERENCE_START.plusSeconds(600),
                REFERENCE_END.plusSeconds(600)
        );

        mockMvc.perform(get(relatedUrl())
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements")
                        .value(3))
                .andExpect(jsonPath("$.totalPages")
                        .value(2))
                .andExpect(jsonPath("$.content.length()")
                        .value(2))
                .andExpect(jsonPath("$.content[0].id")
                        .value(firstId.toString()))
                .andExpect(jsonPath("$.content[1].id")
                        .value(secondId.toString()))
                .andExpect(jsonPath("$.first")
                        .value(true))
                .andExpect(jsonPath("$.last")
                        .value(false));

        mockMvc.perform(get(relatedUrl())
                        .param("page", "1")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()")
                        .value(1))
                .andExpect(jsonPath("$.content[0].id")
                        .value(thirdId.toString()))
                .andExpect(jsonPath("$.page")
                        .value(1))
                .andExpect(jsonPath("$.first")
                        .value(false))
                .andExpect(jsonPath("$.last")
                        .value(true));
    }

    @Test
    void shouldExcludeReferenceIncidentFromResults()
            throws Exception {

        mockMvc.perform(get(relatedUrl()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content")
                        .isEmpty())
                .andExpect(jsonPath("$.totalElements")
                        .value(0));
    }

    @Test
    void shouldReturnNotFoundForUnknownIncident()
            throws Exception {

        mockMvc.perform(get(
                        PATH + "/" + UUID.randomUUID()
                                + "/related"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code")
                        .value("INCIDENT_NOT_FOUND"));
    }

    @Test
    void shouldRejectInvalidUuid()
            throws Exception {

        mockMvc.perform(get(
                        PATH + "/invalid-id/related"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_PARAMETER"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "maxGapMinutes=-1",
            "maxGapMinutes=61",
            "page=-1",
            "size=0",
            "size=101",
            "page=2147483647"
    })
    void shouldRejectInvalidCorrelationParameters(
            String parameter) throws Exception {

        String[] parts =
                parameter.split("=", 2);

        mockMvc.perform(get(relatedUrl())
                        .param(parts[0], parts[1]))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_INCIDENT_QUERY"));
    }

    private UUID createIncident(
            String service,
            String ruleCode,
            IncidentSeverity severity,
            Instant windowStart,
            Instant windowEnd) {

        IncidentEntity incident = new IncidentEntity(
                service,
                ruleCode,
                "Synthetic correlation incident",
                "Incident correlation integration test",
                severity,
                50L,
                windowStart,
                windowEnd
        );

        return repository.saveAndFlush(incident)
                .getId();
    }

    private String relatedUrl() {

        return PATH + "/" + referenceIncidentId
                + "/related";
    }
}
