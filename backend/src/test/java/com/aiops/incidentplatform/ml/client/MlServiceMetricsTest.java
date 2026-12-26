package com.aiops.incidentplatform.ml.client;

import com.aiops.incidentplatform.common.metrics.AiopsMetrics;

import com.aiops.incidentplatform.ml.dto.MlApi;
import com.aiops.incidentplatform.ml.exception.MlServiceException;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import org.springframework.test.web.client.MockRestServiceServer;

import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;

import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class MlServiceMetricsTest {

    private static final String BASE_URL =
            "http://ml.test";

    private static final Instant START =
            Instant.parse("2036-01-01T00:00:00Z");

    private SimpleMeterRegistry registry;

    private MockRestServiceServer server;

    private MlServiceClient client;

    @BeforeEach
    void setUp() {

        registry =
                new SimpleMeterRegistry();

        RestClient.Builder builder =
                RestClient.builder()
                        .baseUrl(BASE_URL);

        server =
                MockRestServiceServer.bindTo(builder)
                        .build();

        client =
                new MlServiceClient(
                        builder.build(),
                        new AiopsMetrics(registry)
                );
    }

    @AfterEach
    void tearDown() {

        registry.close();
    }

    @Test
    void shouldRecordSuccessfulHealthRequest() {

        server.expect(
                        requestTo(BASE_URL + "/health")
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

        client.health();

        assertEquals(

                1.0,

                registry.get("aiops.ml.requests")
                        .tags(
                                "operation", "health",
                                "outcome", "success"
                        )
                        .counter()
                        .count()
        );

        assertEquals(

                1,

                registry.get("aiops.ml.request.duration")
                        .tags(
                                "operation", "health",
                                "outcome", "success"
                        )
                        .timer()
                        .count()
        );

        server.verify();
    }

    @Test
    void shouldRecordHttpFailure() {

        server.expect(
                        requestTo(BASE_URL + "/health")
                )

                .andRespond(
                        withStatus(
                                HttpStatus.SERVICE_UNAVAILABLE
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

                1.0,

                registry.get("aiops.ml.requests")
                        .tags(
                                "operation", "health",
                                "outcome", "http_error"
                        )
                        .counter()
                        .count()
        );

        server.verify();
    }

    @Test
    void shouldRecordSuccessfulModelInference() {

        server.expect(
                        requestTo(
                                BASE_URL + "/api/v1/ml/predict"
                        )
                )

                .andRespond(
                        withSuccess(
                                predictionJson("payment-service"),
                                MediaType.APPLICATION_JSON
                        )
                );

        var prediction =
                client.predictAnomaly(
                        featureVector()
                );

        assertTrue(
                prediction.isAnomaly()
        );

        assertEquals(

                1.0,

                registry.get("aiops.ml.requests")
                        .tags(
                                "operation", "model_prediction",
                                "outcome", "success"
                        )
                        .counter()
                        .count()
        );

        assertEquals(

                1,

                registry.get("aiops.ml.inference.duration")
                        .tag("outcome", "success")
                        .timer()
                        .count()
        );

        server.verify();
    }

    @Test
    void shouldRecordInvalidPredictionAsProtocolFailure() {

        server.expect(
                        requestTo(
                                BASE_URL + "/api/v1/ml/predict"
                        )
                )

                .andRespond(
                        withSuccess(
                                predictionJson("wrong-service"),
                                MediaType.APPLICATION_JSON
                        )
                );

        MlServiceException exception =
                assertThrows(

                        MlServiceException.class,

                        () -> client.predictAnomaly(
                                featureVector()
                        )
                );

        assertEquals(

                MlServiceException.FailureType.PROTOCOL_ERROR,

                exception.getFailureType()
        );

        assertEquals(

                1.0,

                registry.get("aiops.ml.requests")
                        .tags(
                                "operation", "model_prediction",
                                "outcome", "protocol_error"
                        )
                        .counter()
                        .count()
        );

        assertEquals(

                1,

                registry.get("aiops.ml.inference.duration")
                        .tag("outcome", "protocol_error")
                        .timer()
                        .count()
        );

        assertNull(

                registry.find("aiops.ml.requests")
                        .tags(
                                "operation", "model_prediction",
                                "outcome", "success"
                        )
                        .counter()
        );

        server.verify();
    }

    private MlApi.FeatureVector featureVector() {

        return new MlApi.FeatureVector(

                "payment-service",

                START,

                START.plusSeconds(300),

                300.0,

                20,

                10,

                1,

                0.5,

                0.05,

                4.0,

                1,

                Map.of(

                        "TRACE", 0,

                        "DEBUG", 0,

                        "INFO", 9,

                        "WARN", 1,

                        "ERROR", 10
                )
        );
    }

    private String predictionJson(
            String serviceName
    ) {

        return """
                {
                  "serviceName": "%s",
                  "windowStart": "2036-01-01T00:00:00Z",
                  "windowEnd": "2036-01-01T00:05:00Z",
                  "algorithm": "IsolationForest",
                  "modelVersion": "1.0",
                  "featureSchemaVersion": "1.0",
                  "anomalyScore": 0.7,
                  "threshold": 0.55,
                  "isAnomaly": true,
                  "features": {
                    "error_rate": 0.5,
                    "warning_rate": 0.05,
                    "logs_per_minute": 4.0,
                    "unique_template_ratio": 0.05
                  }
                }
                """.formatted(serviceName);
    }
}
