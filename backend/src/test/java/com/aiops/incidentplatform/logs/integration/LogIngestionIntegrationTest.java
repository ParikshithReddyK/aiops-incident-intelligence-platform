
package com.aiops.incidentplatform.logs.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import com.aiops.incidentplatform.config.PostgresTestConfiguration;
import org.springframework.context.annotation.Import;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
@AutoConfigureMockMvc
class LogIngestionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldAcceptValidLogEvent() throws Exception {

        String request = """
                {
                    "serviceName": "payment-service",
                    "level": "ERROR",
                    "message": "Database connection timed out",
                    "timestamp": "2026-12-04T10:30:00Z"
                }
                """;

        mockMvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.serviceName")
                        .value("payment-service"))
                .andExpect(jsonPath("$.level").value("ERROR"))
                .andExpect(jsonPath("$.message")
                        .value("Database connection timed out"))
                .andExpect(jsonPath("$.receivedAt").exists());
    }

    @Test
    void shouldRejectBlankServiceName() throws Exception {

        String request = """
                {
                    "serviceName": "",
                    "level": "ERROR",
                    "message": "Connection failed",
                    "timestamp": "2026-12-04T10:30:00Z"
                }
                """;

        mockMvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRejectBlankMessage() throws Exception {

        String request = """
                {
                    "serviceName": "payment-service",
                    "level": "ERROR",
                    "message": "",
                    "timestamp": "2026-12-04T10:30:00Z"
                }
                """;

        mockMvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRejectInvalidLogLevel() throws Exception {

        String request = """
                {
                    "serviceName": "payment-service",
                    "level": "INVALID",
                    "message": "Connection failed",
                    "timestamp": "2026-12-04T10:30:00Z"
                }
                """;

        mockMvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRejectMissingTimestamp() throws Exception {

        String request = """
                {
                    "serviceName": "payment-service",
                    "level": "ERROR",
                    "message": "Connection failed"
                }
                """;

        mockMvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());
    }
}
