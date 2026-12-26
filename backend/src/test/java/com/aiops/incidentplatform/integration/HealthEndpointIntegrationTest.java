package com.aiops.incidentplatform.integration;

import com.aiops.incidentplatform.config.PostgresTestConfiguration;

import org.junit.jupiter.api.Test;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;

import org.springframework.context.annotation.Import;

import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest

@ActiveProfiles("default")

@Import(PostgresTestConfiguration.class)

@AutoConfigureMockMvc

@AutoConfigureMetrics

class HealthEndpointIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldReturnApplicationHealthUp()
            throws Exception {

        mockMvc.perform(
                        get("/actuator/health")
                )
                .andExpect(
                        status().isOk()
                )
                .andExpect(
                        jsonPath("$.status")
                                .value("UP")
                );
    }

    @Test
    void shouldReturnLivenessUp()
            throws Exception {

        mockMvc.perform(
                        get("/actuator/health/liveness")
                )
                .andExpect(
                        status().isOk()
                )
                .andExpect(
                        jsonPath("$.status")
                                .value("UP")
                );
    }

    @Test
    void shouldReturnReadinessUp()
            throws Exception {

        mockMvc.perform(
                        get("/actuator/health/readiness")
                )
                .andExpect(
                        status().isOk()
                )
                .andExpect(
                        jsonPath("$.status")
                                .value("UP")
                );
    }

    @Test
    void shouldNotExposeInternalHealthDetails()
            throws Exception {

        mockMvc.perform(
                        get("/actuator/health")
                )
                .andExpect(
                        status().isOk()
                )
                .andExpect(
                        jsonPath("$.components")
                                .doesNotExist()
                )
                .andExpect(
                        jsonPath("$.details")
                                .doesNotExist()
                );
    }

    @ParameterizedTest

    @ValueSource(strings = {
            "/actuator/prometheus",
            "/actuator/metrics",
            "/actuator/env",
            "/actuator/beans",
            "/actuator/configprops"
    })

    void shouldNotExposeUnapprovedEndpointsByDefault(
            String endpoint
    ) throws Exception {

        mockMvc.perform(
                        get(endpoint)
                )
                .andExpect(
                        status().isNotFound()
                );
    }
}
