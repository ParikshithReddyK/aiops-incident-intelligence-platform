package com.aiops.incidentplatform.ml.client;

import com.aiops.incidentplatform.ml.dto.MlApi;
import com.aiops.incidentplatform.ml.dto.MlModelApi;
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
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;

import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class MlModelClientTest {

    private static final String BASE_URL =
            "http://localhost:8000";

    private static final String SERVICE =
            "payment-service";

    private static final Instant START =
            Instant.parse(
                    "2026-12-22T10:00:00Z"
            );

    private static final String MODEL_PATH =
            BASE_URL + "/api/v1/ml/model";

    private static final String PREDICTION_PATH =
            BASE_URL + "/api/v1/ml/predict";

    private static final double THRESHOLD =
            0.5475516268099264;

    private static final String MODEL_JSON = """
            {
              "algorithm": "IsolationForest",
              "modelVersion": "1.0",
              "featureSchemaVersion": "1.0",
              "featureNames": [
                "error_rate",
                "warning_rate",
                "logs_per_minute",
                "unique_template_ratio"
              ],
              "threshold": 0.5475516268099264,
              "trainingRows": 2000,
              "validationRows": 300,
              "testRows": 400,
              "testMetrics": {
                "rows": 400,
                "accuracy": 0.945,
                "precision": 0.8536585365853658,
                "recall": 0.875,
                "f1_score": 0.8641975308641975,
                "roc_auc": 0.9842578125,
                "average_precision": 0.9256470324895696,
                "true_positives": 70,
                "false_positives": 12,
                "true_negatives": 308,
                "false_negatives": 10,
                "threshold": 0.5475516268099264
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
    void shouldRetrieveModelInformation() {

        expectModelInformation(MODEL_JSON);

        MlModelApi.ModelInformationResponse response =
                client.modelInformation();

        assertEquals(
                "IsolationForest",
                response.algorithm()
        );

        assertEquals(
                "1.0",
                response.modelVersion()
        );

        assertEquals(
                MlModelApi.FEATURE_NAMES,
                response.featureNames()
        );

        assertEquals(
                THRESHOLD,
                response.threshold(),
                1e-12
        );

        assertEquals(
                2000,
                response.trainingRows()
        );

        assertEquals(
                300,
                response.validationRows()
        );

        assertEquals(
                400,
                response.testRows()
        );

        MlModelApi.EvaluationMetrics metrics =
                response.testMetrics();

        assertEquals(
                0.945,
                metrics.accuracy(),
                1e-12
        );

        assertEquals(
                0.9842578125,
                metrics.rocAuc(),
                1e-12
        );

        assertEquals(
                0.8641975308641975,
                metrics.f1Score(),
                1e-12
        );

        assertEquals(70, metrics.truePositives());
        assertEquals(308, metrics.trueNegatives());

        assertEquals(12, metrics.falsePositives());
        assertEquals(10, metrics.falseNegatives());
    }

    @Test
    void shouldPredictAnomalousWindow() {

        server.expect(
                        requestTo(PREDICTION_PATH)
                )

                .andExpect(
                        method(HttpMethod.POST)
                )

                .andExpect(
                        content()
                                .contentTypeCompatibleWith(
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
                        jsonPath("$.windowEnd")
                                .value(
                                        "2026-12-22T10:05:00Z"
                                )
                )

                .andExpect(
                        jsonPath("$.totalLogs")
                                .value(20)
                )

                .andExpect(
                        jsonPath("$.errorCount")
                                .value(10)
                )

                .andExpect(
                        jsonPath("$.severityCounts.ERROR")
                                .value(10)
                )

                .andRespond(
                        withSuccess(
                                predictionJson(
                                        0.68,
                                        true
                                ),
                                MediaType.APPLICATION_JSON
                        )
                );

        MlModelApi.PredictionResponse response =
                client.predictAnomaly(
                        featureVector()
                );

        assertEquals(
                SERVICE,
                response.serviceName()
        );

        assertEquals(
                START,
                response.windowStart()
        );

        assertEquals(
                0.68,
                response.anomalyScore(),
                1e-12
        );

        assertTrue(response.isAnomaly());

        assertEquals(
                0.5,
                response.features().get("error_rate"),
                1e-12
        );
    }

    @Test
    void shouldReturnNormalClassification() {

        expectPrediction(
                predictionJson(
                        0.41,
                        false
                )
        );

        MlModelApi.PredictionResponse response =
                client.predictAnomaly(
                        featureVector()
                );

        assertFalse(response.isAnomaly());

        assertTrue(
                response.anomalyScore()
                < response.threshold()
        );
    }

    @Test
    void shouldClassifyThresholdEqualityAsAnomaly() {

        expectPrediction(
                predictionJson(
                        THRESHOLD,
                        true
                )
        );

        MlModelApi.PredictionResponse response =
                client.predictAnomaly(
                        featureVector()
                );

        assertTrue(response.isAnomaly());

        assertEquals(
                response.threshold(),
                response.anomalyScore()
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {302, 422, 503})
    void shouldHandlePredictionHttpFailures(
            int status
    ) {

        server.expect(
                        requestTo(PREDICTION_PATH)
                )

                .andExpect(
                        method(HttpMethod.POST)
                )

                .andRespond(
                        withStatus(
                                HttpStatusCode.valueOf(
                                        status
                                )
                        )

                        .contentType(
                                MediaType.TEXT_PLAIN
                        )

                        .body(
                                "synthetic-sensitive-response"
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
    void shouldHandlePredictionNetworkFailure() {

        server.expect(
                        requestTo(PREDICTION_PATH)
                )

                .andRespond(request -> {
                    throw new IOException(
                            "Simulated connection failure"
                    );
                });

        MlServiceException exception =
                assertThrows(
                        MlServiceException.class,
                        () -> client.predictAnomaly(
                                featureVector()
                        )
                );

        assertEquals(
                MlServiceException.FailureType.UNAVAILABLE,
                exception.getFailureType()
        );
    }

    @Test
    void shouldRejectMismatchedService() {

        expectPrediction(
                predictionJson(0.68, true)
                        .replace(
                                "payment-service",
                                "inventory-service"
                        )
        );

        assertPredictionProtocolError();
    }

    @Test
    void shouldRejectMismatchedWindow() {

        expectPrediction(
                predictionJson(0.68, true)
                        .replace(
                                "2026-12-22T10:05:00Z",
                                "2026-12-22T10:10:00Z"
                        )
        );

        assertPredictionProtocolError();
    }

    @Test
    void shouldRejectContradictoryClassification() {

        expectPrediction(
                predictionJson(
                        0.68,
                        false
                )
        );

        assertPredictionProtocolError();
    }

    @Test
    void shouldRejectUnsupportedFeatureSchema() {

        expectPrediction(
                predictionJson(0.68, true)
                        .replace(
                                "\"featureSchemaVersion\": \"1.0\"",
                                "\"featureSchemaVersion\": \"2.0\""
                        )
        );

        assertPredictionProtocolError();
    }

    @Test
    void shouldRejectMismatchedFeatureValues() {

        expectPrediction(
                predictionJson(0.68, true)
                        .replace(
                                "\"error_rate\": 0.5",
                                "\"error_rate\": 0.4"
                        )
        );

        assertPredictionProtocolError();
    }

    @Test
    void shouldRejectUnexpectedFeatureNames() {

        expectPrediction(
                predictionJson(0.68, true)
                        .replace(
                                "\"error_rate\"",
                                "\"unknown_feature\""
                        )
        );

        assertPredictionProtocolError();
    }

    @Test
    void shouldRejectInvalidAnomalyScore() {

        expectPrediction(
                predictionJson(
                        1.5,
                        true
                )
        );

        assertPredictionProtocolError();
    }

    @Test
    void shouldRejectMissingPredictionFields() {

        expectPrediction(
                """
                {
                  "serviceName": "payment-service",
                  "isAnomaly": true
                }
                """
        );

        assertPredictionProtocolError();
    }

    @Test
    void shouldRejectInvalidModelInformation() {

        expectModelInformation(
                MODEL_JSON.replace(
                        "\"testRows\": 400",
                        "\"testRows\": 500"
                )
        );

        MlServiceException exception =
                assertThrows(
                        MlServiceException.class,
                        client::modelInformation
                );

        assertEquals(
                MlServiceException.FailureType.PROTOCOL_ERROR,
                exception.getFailureType()
        );
    }

    private void expectModelInformation(
            String json
    ) {

        server.expect(
                        requestTo(MODEL_PATH)
                )

                .andExpect(
                        method(HttpMethod.GET)
                )

                .andRespond(
                        withSuccess(
                                json,
                                MediaType.APPLICATION_JSON
                        )
                );
    }

    private void expectPrediction(
            String json
    ) {

        server.expect(
                        requestTo(PREDICTION_PATH)
                )

                .andExpect(
                        method(HttpMethod.POST)
                )

                .andRespond(
                        withSuccess(
                                json,
                                MediaType.APPLICATION_JSON
                        )
                );
    }

    private void assertPredictionProtocolError() {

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
    }

    private static String predictionJson(
            double score,
            boolean anomalous
    ) {

        return """
                {
                  "serviceName": "payment-service",
                  "windowStart": "2026-12-22T10:00:00Z",
                  "windowEnd": "2026-12-22T10:05:00Z",
                  "algorithm": "IsolationForest",
                  "modelVersion": "1.0",
                  "featureSchemaVersion": "1.0",
                  "anomalyScore": %s,
                  "threshold": 0.5475516268099264,
                  "isAnomaly": %s,
                  "features": {
                    "error_rate": 0.5,
                    "warning_rate": 0.05,
                    "logs_per_minute": 4.0,
                    "unique_template_ratio": 0.05
                  }
                }
                """.formatted(
                        Double.toString(score),
                        Boolean.toString(anomalous)
                );
    }

    private static MlApi.FeatureVector featureVector() {

        return new MlApi.FeatureVector(
                SERVICE,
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
}
