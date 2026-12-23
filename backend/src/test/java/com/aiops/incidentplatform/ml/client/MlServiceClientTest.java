package com.aiops.incidentplatform.ml.client;

import com.aiops.incidentplatform.ml.dto.MlApi;
import com.aiops.incidentplatform.ml.exception.MlServiceException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class MlServiceClientTest {

    private static final String BASE_URL =
            "http://localhost:8000";

    private static final String SERVICE =
            "payment-service";

    private static final Instant START =
            Instant.parse("2026-12-22T10:00:00Z");

    private static final String FEATURE_JSON = """
            {
              "serviceName": "payment-service",
              "windowStart": "2026-12-22T10:00:00Z",
              "windowEnd": "2026-12-22T10:05:00Z",
              "durationSeconds": 300.0,
              "totalLogs": 20,
              "errorCount": 10,
              "warningCount": 1,
              "errorRate": 0.5,
              "warningRate": 0.05,
              "logsPerMinute": 4.0,
              "uniqueMessageTemplates": 1,
              "severityCounts": {
                "TRACE": 0,
                "DEBUG": 0,
                "INFO": 9,
                "WARN": 1,
                "ERROR": 10
              }
            }
            """;

    private MockRestServiceServer server;

    private MlServiceClient client;

    @BeforeEach
    void setUp() {

        RestClient.Builder builder =
                RestClient.builder()
                        .baseUrl(BASE_URL);

        server = MockRestServiceServer
                .bindTo(builder)
                .build();

        client = new MlServiceClient(
                builder.build()
        );
    }

    @AfterEach
    void verifyRequests() {
        server.verify();
    }

    @Test
    void shouldRetrieveMlServiceHealth() {

        server.expect(
                        requestTo(BASE_URL + "/health")
                )

                .andExpect(
                        method(HttpMethod.GET)
                )

                .andRespond(
                        withSuccess(
                                """
                                {
                                  "status": "UP",
                                  "service": "aiops-ml-service",
                                  "version": "0.1.0"
                                }
                                """,

                                MediaType.APPLICATION_JSON
                        )
                );

        MlApi.HealthResponse response =
                client.health();

        assertEquals(
                "UP",
                response.status()
        );

        assertEquals(
                "aiops-ml-service",
                response.service()
        );

        assertEquals(
                "0.1.0",
                response.version()
        );
    }

    @Test
    void shouldExtractFeatures() {

        server.expect(
                        requestTo(
                                BASE_URL
                                + "/api/v1/features/extract"
                        )
                )

                .andExpect(
                        method(HttpMethod.POST)
                )

                .andExpect(
                        content().contentTypeCompatibleWith(
                                MediaType.APPLICATION_JSON
                        )
                )

                .andExpect(
                        jsonPath("$.serviceName")
                                .value(SERVICE)
                )

                .andExpect(
                        jsonPath("$.windowStart")
                                .value(
                                        "2026-12-22T10:00:00Z"
                                )
                )

                .andExpect(
                        jsonPath("$.logs.length()")
                                .value(20)
                )

                .andExpect(
                        jsonPath("$.logs[0].level")
                                .value("ERROR")
                )

                .andRespond(
                        withSuccess(
                                FEATURE_JSON,
                                MediaType.APPLICATION_JSON
                        )
                );

        List<MlApi.LogSample> logs =
                IntStream.range(0, 20)

                        .mapToObj(index ->
                                new MlApi.LogSample(
                                        null,
                                        SERVICE,

                                        index < 10
                                                ? "ERROR"
                                                : index == 10
                                                    ? "WARN"
                                                    : "INFO",

                                        "Synthetic event",
                                        START,
                                        null
                                )
                        )

                        .toList();

        MlApi.FeatureExtractionRequest request =
                new MlApi.FeatureExtractionRequest(
                        SERVICE,
                        START,
                        START.plusSeconds(300),
                        logs
                );

        MlApi.FeatureVector result =
                client.extractFeatures(request);

        assertEquals(
                SERVICE,
                result.serviceName()
        );

        assertEquals(
                20,
                result.totalLogs()
        );

        assertEquals(
                10,
                result.errorCount()
        );

        assertEquals(
                0.5,
                result.errorRate(),
                0.00001
        );

        assertEquals(
                START,
                result.windowStart()
        );

        assertEquals(
                10,
                result.severityCounts().get("ERROR")
        );
    }

    @Test
    void shouldDetectAnomalies() {

        String anomalyJson = """
                {
                  "serviceName": "payment-service",
                  "status": "ANOMALY_DETECTED",
                  "isAnomaly": true,
                  "assessmentComplete": true,
                  "zThreshold": 3.0,
                  "current": %s,
                  "assessments": [
                    {
                      "metric": "errorRate",
                      "status": "ANOMALOUS",
                      "currentValue": 0.5,
                      "baselineSamples": 5,
                      "baselineMean": 0.05,
                      "baselineStdDev": 0.0,
                      "delta": 0.45,
                      "zScore": null,
                      "minimumIncrease": 0.05,
                      "reason": "Meaningful increase"
                    },
                    {
                      "metric": "warningRate",
                      "status": "NORMAL",
                      "currentValue": 0.05,
                      "baselineSamples": 5,
                      "baselineMean": 0.05,
                      "baselineStdDev": 0.0,
                      "delta": 0.0,
                      "zScore": null,
                      "minimumIncrease": 0.05,
                      "reason": "No meaningful increase"
                    },
                    {
                      "metric": "logsPerMinute",
                      "status": "NORMAL",
                      "currentValue": 4.0,
                      "baselineSamples": 5,
                      "baselineMean": 4.0,
                      "baselineStdDev": 0.0,
                      "delta": 0.0,
                      "zScore": null,
                      "minimumIncrease": 1.0,
                      "reason": "No meaningful increase"
                    }
                  ]
                }
                """.formatted(FEATURE_JSON);

        server.expect(
                        requestTo(
                                BASE_URL
                                + "/api/v1/anomalies/detect"
                        )
                )

                .andExpect(
                        method(HttpMethod.POST)
                )

                .andExpect(
                        jsonPath("$.baseline.length()")
                                .value(5)
                )

                .andExpect(
                        jsonPath("$.current.errorRate")
                                .value(0.5)
                )

                .andRespond(
                        withSuccess(
                                anomalyJson,
                                MediaType.APPLICATION_JSON
                        )
                );

        List<MlApi.FeatureVector> baseline =
                IntStream.range(0, 5)

                        .mapToObj(index ->
                                featureVector(
                                        START.minusSeconds(
                                                (5L - index) * 300
                                        ),
                                        1
                                )
                        )

                        .toList();

        MlApi.AnomalyDetectionRequest request =
                new MlApi.AnomalyDetectionRequest(
                        baseline,
                        featureVector(START, 10)
                );

        MlApi.AnomalyDetectionResponse response =
                client.detectAnomalies(request);

        assertTrue(response.isAnomaly());

        assertTrue(
                response.assessmentComplete()
        );

        assertEquals(
                MlApi.AssessmentStatus.ANOMALY_DETECTED,
                response.status()
        );

        assertEquals(
                3,
                response.assessments().size()
        );

        MlApi.MetricAssessment error =
                response.assessments().getFirst();

        assertEquals(
                "errorRate",
                error.metric()
        );

        assertEquals(
                MlApi.MetricStatus.ANOMALOUS,
                error.status()
        );

        assertNull(error.zScore());

        assertEquals(
                0.45,
                error.delta(),
                0.00001
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {302, 422, 503})
    void shouldHandleHttpFailures(
            int status
    ) {

        server.expect(
                        requestTo(BASE_URL + "/health")
                )

                .andRespond(
                        withStatus(
                                HttpStatusCode.valueOf(status)
                        )

                        .body(
                                "synthetic-sensitive-response"
                        )

                        .contentType(
                                MediaType.TEXT_PLAIN
                        )
                );

        MlServiceException exception =
                assertThrows(
                        MlServiceException.class,
                        client::health
                );

        assertEquals(
                MlServiceException.FailureType.HTTP_ERROR,
                exception.getFailureType()
        );

        assertEquals(
                status,
                exception.getHttpStatus()
        );

        assertFalse(
                exception.getMessage().contains(
                        "synthetic-sensitive-response"
                )
        );
    }

    @Test
    void shouldHandleNetworkFailures() {

        server.expect(
                        requestTo(BASE_URL + "/health")
                )

                .andRespond(request -> {

                    throw new IOException(
                            "Simulated connection failure"
                    );
                });

        MlServiceException exception =
                assertThrows(
                        MlServiceException.class,
                        client::health
                );

        assertEquals(
                MlServiceException.FailureType.UNAVAILABLE,
                exception.getFailureType()
        );

        assertNull(
                exception.getHttpStatus()
        );
    }

    @Test
    void shouldRejectEmptyResponse() {

        server.expect(
                        requestTo(BASE_URL + "/health")
                )

                .andRespond(
                        withSuccess()
                );

        MlServiceException exception =
                assertThrows(
                        MlServiceException.class,
                        client::health
                );

        assertEquals(
                MlServiceException.FailureType.PROTOCOL_ERROR,
                exception.getFailureType()
        );
    }

    @Test
    void shouldRejectMalformedJson() {

        server.expect(
                        requestTo(BASE_URL + "/health")
                )

                .andRespond(
                        withSuccess(
                                "{invalid-json",
                                MediaType.APPLICATION_JSON
                        )
                );

        MlServiceException exception =
                assertThrows(
                        MlServiceException.class,
                        client::health
                );

        assertEquals(
                MlServiceException.FailureType.PROTOCOL_ERROR,
                exception.getFailureType()
        );
    }

    @Test
    void shouldRejectIncompleteResponse() {

        server.expect(
                        requestTo(BASE_URL + "/health")
                )

                .andRespond(
                        withSuccess(
                                """
                                {"status": "UP"}
                                """,

                                MediaType.APPLICATION_JSON
                        )
                );

        MlServiceException exception =
                assertThrows(
                        MlServiceException.class,
                        client::health
                );

        assertEquals(
                MlServiceException.FailureType.PROTOCOL_ERROR,
                exception.getFailureType()
        );
    }

    private MlApi.FeatureVector featureVector(
            Instant start,
            int errors
    ) {

        return new MlApi.FeatureVector(
                SERVICE,
                start,
                start.plusSeconds(300),
                300.0,
                20,
                errors,
                1,
                errors / 20.0,
                0.05,
                4.0,
                1,

                Map.of(
                        "TRACE", 0,
                        "DEBUG", 0,
                        "INFO", 19 - errors,
                        "WARN", 1,
                        "ERROR", errors
                )
        );
    }
}
