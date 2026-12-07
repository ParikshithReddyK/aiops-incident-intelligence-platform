
package com.aiops.incidentplatform.logs.integration;

import com.aiops.incidentplatform.config.PostgresTestConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import com.aiops.incidentplatform.logs.entity.LogEventEntity;
import com.aiops.incidentplatform.logs.model.LogLevel;
import com.aiops.incidentplatform.logs.repository.LogEventRepository;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;


import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;



@SpringBootTest
@Import(PostgresTestConfiguration.class)
@AutoConfigureMockMvc

class LogRetrievalIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
private LogEventRepository logEventRepository;

    @Test
    void shouldRetrieveAllLogs() throws Exception {

        String id = createLog(uniqueServiceName(), "INFO");

        mockMvc.perform(get("/api/v1/logs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(id)));
    }

    @Test
    void shouldRetrieveLogById() throws Exception {

        String serviceName = uniqueServiceName();
        String id = createLog(serviceName, "ERROR");

        mockMvc.perform(get("/api/v1/logs/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.serviceName").value(serviceName))
                .andExpect(jsonPath("$.level").value("ERROR"));
    }

    @Test
    void shouldFilterLogsByLevel() throws Exception {

        String id = createLog(uniqueServiceName(), "ERROR");

        mockMvc.perform(get("/api/v1/logs")
                        .param("level", "ERROR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(id)))
                .andExpect(jsonPath("$[*].level",
                        everyItem(is("ERROR"))));
    }

    @Test
    void shouldFilterLogsByServiceName() throws Exception {

        String serviceName = uniqueServiceName();

        createLog(serviceName, "ERROR");
        createLog(serviceName, "WARN");
        createLog(uniqueServiceName(), "INFO");

        mockMvc.perform(get("/api/v1/logs")
                        .param("serviceName", serviceName))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].serviceName",
                        everyItem(is(serviceName))));
    }

    @Test
    void shouldApplyCombinedFilters() throws Exception {

        String serviceName = uniqueServiceName();

        String expectedId = createLog(serviceName, "ERROR");

        createLog(serviceName, "INFO");
        createLog(uniqueServiceName(), "ERROR");

        mockMvc.perform(get("/api/v1/logs")
                        .param("serviceName", serviceName)
                        .param("level", "ERROR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(expectedId));
    }

    @Test
    void shouldReturnNotFoundForMissingLog() throws Exception {

        UUID id = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/logs/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("LOG_NOT_FOUND"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void shouldRejectInvalidUuid() throws Exception {

        mockMvc.perform(get("/api/v1/logs/invalid-id"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code")
                        .value("INVALID_PARAMETER"));
    }

    @Test
    void shouldRejectInvalidLevelFilter() throws Exception {

        mockMvc.perform(get("/api/v1/logs")
                        .param("level", "INVALID"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_PARAMETER"));
    }

    
@Test
void shouldPersistLogInDatabase() throws Exception {

    String serviceName = uniqueServiceName();
    String id = createLog(serviceName, "ERROR");

    LogEventEntity entity = logEventRepository
            .findById(UUID.fromString(id))
            .orElseThrow();

    assertEquals(serviceName, entity.getServiceName());
    assertEquals(LogLevel.ERROR, entity.getLevel());
    assertEquals(
            "Synthetic application log",
            entity.getMessage()
    );
    assertEquals(
            Instant.parse("2026-12-05T06:30:00Z"),
            entity.getTimestamp()
    );
}



@Test
void shouldRetrievePersistedLogsInDescendingOrder()
        throws Exception {

    String serviceName = uniqueServiceName();

    UUID olderId = UUID.randomUUID();
    UUID newerId = UUID.randomUUID();

    logEventRepository.save(new LogEventEntity(
            olderId,
            serviceName,
            LogLevel.ERROR,
            "Older event",
            Instant.parse("2026-12-06T06:00:00Z"),
            Instant.parse("2026-12-06T06:01:00Z")
    ));

    logEventRepository.save(new LogEventEntity(
            newerId,
            serviceName,
            LogLevel.ERROR,
            "Newer event",
            Instant.parse("2026-12-06T06:05:00Z"),
            Instant.parse("2026-12-06T06:06:00Z")
    ));

    mockMvc.perform(get("/api/v1/logs")
                    .param("serviceName", serviceName))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(2)))
            .andExpect(jsonPath("$[0].id")
                    .value(newerId.toString()))
            .andExpect(jsonPath("$[1].id")
                    .value(olderId.toString()));
}


    @Test
    void shouldReturnFieldValidationErrors() throws Exception {

        String request = """
                {
                    "serviceName": "",
                    "level": "ERROR",
                    "message": "",
                    "timestamp": "2026-12-05T06:30:00Z"
                }
                """;

        mockMvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.serviceName")
                        .value("Service name is required"))
                .andExpect(jsonPath("$.errors.message")
                        .value("Log message is required"));
    }

    @Test
    void shouldRejectMalformedRequestBody() throws Exception {

        mockMvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_REQUEST_BODY"));
    }

    private String createLog(String serviceName, String level)
            throws Exception {

        String request = """
                {
                    "serviceName": "%s",
                    "level": "%s",
                    "message": "Synthetic application log",
                    "timestamp": "2026-12-05T06:30:00Z"
                }
                """.formatted(serviceName, level);

        String response = mockMvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return JsonPath.read(response, "$.id");
    }

    private String uniqueServiceName() {
        return "test-service-" + UUID.randomUUID();
    }
}
