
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
class IncidentRetrievalIntegrationTest {

    private static final String PATH = "/api/v1/incidents";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IncidentRepository repository;

    private String serviceName;
    private UUID incidentId;

    @BeforeEach
    void setUp() {

        serviceName = "incident-api-test-" + UUID.randomUUID();

        IncidentEntity incident = createIncident(
                IncidentSeverity.HIGH,
                "2030-01-01T10:00:00Z"
        );

        incidentId = repository.saveAndFlush(incident)
                .getId();

        IncidentEntity secondIncident = createIncident(
                IncidentSeverity.MEDIUM,
                "2030-01-01T10:05:00Z"
        );

        secondIncident.acknowledge();

        repository.saveAndFlush(secondIncident);
    }

    @Test
    void shouldReturnPaginatedIncidents() throws Exception {

        mockMvc.perform(get(PATH)
                        .param("serviceName", serviceName)
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(false));
    }

    @Test
    void shouldFilterByStatusSeverityAndService()
            throws Exception {

        mockMvc.perform(get(PATH)
                        .param("serviceName", serviceName)
                        .param("severity", "HIGH")
                        .param("status", "OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id")
                        .value(incidentId.toString()))
                .andExpect(jsonPath("$.content[0].severity")
                        .value("HIGH"))
                .andExpect(jsonPath("$.content[0].status")
                        .value("OPEN"));
    }

    @Test
    void shouldRetrieveIncidentById() throws Exception {

        mockMvc.perform(get(PATH + "/" + incidentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id")
                        .value(incidentId.toString()))
                .andExpect(jsonPath("$.serviceName")
                        .value(serviceName))
                .andExpect(jsonPath("$.ruleCode")
                        .value("ERROR_FREQUENCY"))
                .andExpect(jsonPath("$.eventCount").value(50))
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    void shouldReturnNotFoundForUnknownIncident()
            throws Exception {

        mockMvc.perform(get(PATH + "/" + UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code")
                        .value("INCIDENT_NOT_FOUND"));
    }

    @Test
    void shouldReturnEmptyResults() throws Exception {

        mockMvc.perform(get(PATH)
                        .param("serviceName", serviceName + "-missing"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "page=-1",
            "size=0",
            "size=101"
    })
    void shouldRejectInvalidPagination(String parameter)
            throws Exception {

        String[] parts = parameter.split("=", 2);

        mockMvc.perform(get(PATH)
                        .param(parts[0], parts[1]))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_INCIDENT_QUERY"));
    }

    @Test
    void shouldRejectInvalidStatus() throws Exception {

        mockMvc.perform(get(PATH)
                        .param("status", "INVALID"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_PARAMETER"));
    }

    @Test
    void shouldRejectInvalidUuid() throws Exception {

        mockMvc.perform(get(PATH + "/invalid-id"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_PARAMETER"));
    }

    private IncidentEntity createIncident(
            IncidentSeverity severity,
            String timestamp) {

        Instant start = Instant.parse(timestamp);

        return new IncidentEntity(
                serviceName,
                "ERROR_FREQUENCY",
                "High error frequency",
                "Synthetic incident for API testing",
                severity,
                50L,
                start,
                start.plusSeconds(300)
        );
    }
}
