package com.aiops.incidentplatform.ml.client;

import com.aiops.incidentplatform.common.metrics.AiopsMetrics;
import com.aiops.incidentplatform.common.metrics.AiopsMetrics.MlOperation;
import com.aiops.incidentplatform.common.metrics.AiopsMetrics.Outcome;

import com.aiops.incidentplatform.ml.dto.MlApi;
import com.aiops.incidentplatform.ml.dto.MlModelApi;

import com.aiops.incidentplatform.ml.exception.MlServiceException;

import org.springframework.http.MediaType;

import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

public final class MlServiceClient {

    private static final String HEALTH_PATH =
            "/health";

    private static final String FEATURE_EXTRACTION_PATH =
            "/api/v1/features/extract";

    private static final String ANOMALY_DETECTION_PATH =
            "/api/v1/anomalies/detect";

    private static final String MODEL_INFORMATION_PATH =
            "/api/v1/ml/model";

    private static final String MODEL_PREDICTION_PATH =
            "/api/v1/ml/predict";

    private static final double FEATURE_TOLERANCE =
            1e-9;

    private final RestClient restClient;

    private final AiopsMetrics metrics;

    public MlServiceClient(
            RestClient restClient
    ) {

        this(
                restClient,
                AiopsMetrics.disabled()
        );
    }

    public MlServiceClient(
            RestClient restClient,
            AiopsMetrics metrics
    ) {

        this.restClient =
                Objects.requireNonNull(restClient);

        this.metrics =
                Objects.requireNonNull(metrics);
    }

    public MlApi.HealthResponse health() {

        return observe(
                MlOperation.HEALTH,

                () -> execute(
                        () -> restClient.get()
                                .uri(HEALTH_PATH)
                                .accept(MediaType.APPLICATION_JSON)
                                .retrieve(),

                        MlApi.HealthResponse.class
                )
        );
    }

    public MlApi.FeatureVector extractFeatures(
            MlApi.FeatureExtractionRequest request
    ) {

        Objects.requireNonNull(request);

        return observe(
                MlOperation.FEATURE_EXTRACTION,

                () -> execute(
                        () -> restClient.post()
                                .uri(FEATURE_EXTRACTION_PATH)
                                .contentType(MediaType.APPLICATION_JSON)
                                .accept(MediaType.APPLICATION_JSON)
                                .body(request)
                                .retrieve(),

                        MlApi.FeatureVector.class
                )
        );
    }

    public MlApi.AnomalyDetectionResponse detectAnomalies(
            MlApi.AnomalyDetectionRequest request
    ) {

        Objects.requireNonNull(request);

        return observe(
                MlOperation.STATISTICAL_DETECTION,

                () -> execute(
                        () -> restClient.post()
                                .uri(ANOMALY_DETECTION_PATH)
                                .contentType(MediaType.APPLICATION_JSON)
                                .accept(MediaType.APPLICATION_JSON)
                                .body(request)
                                .retrieve(),

                        MlApi.AnomalyDetectionResponse.class
                )
        );
    }

    public MlModelApi.ModelInformationResponse modelInformation() {

        return observe(
                MlOperation.MODEL_INFORMATION,

                () -> execute(
                        () -> restClient.get()
                                .uri(MODEL_INFORMATION_PATH)
                                .accept(MediaType.APPLICATION_JSON)
                                .retrieve(),

                        MlModelApi.ModelInformationResponse.class
                )
        );
    }

    public MlModelApi.PredictionResponse predictAnomaly(
            MlApi.FeatureVector request
    ) {

        Objects.requireNonNull(request);

        return observe(
                MlOperation.MODEL_PREDICTION,

                () -> {

                    MlModelApi.PredictionResponse response =
                            execute(
                                    () -> restClient.post()
                                            .uri(MODEL_PREDICTION_PATH)
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .accept(MediaType.APPLICATION_JSON)
                                            .body(request)
                                            .retrieve(),

                                    MlModelApi.PredictionResponse.class
                            );

                    validatePredictionResponse(
                            request,
                            response
                    );

                    return response;
                }
        );
    }

    private <T> T observe(
            MlOperation operation,
            Supplier<T> action
    ) {

        long startedAt =
                System.nanoTime();

        Outcome outcome =
                Outcome.FAILED;

        try {

            T result =
                    action.get();

            outcome =
                    Outcome.SUCCESS;

            return result;

        } catch (MlServiceException exception) {

            outcome = switch (
                    exception.getFailureType()
            ) {

                case HTTP_ERROR ->
                        Outcome.HTTP_ERROR;

                case UNAVAILABLE ->
                        Outcome.UNAVAILABLE;

                case PROTOCOL_ERROR ->
                        Outcome.PROTOCOL_ERROR;
            };

            throw exception;

        } finally {

            metrics.recordMlRequest(
                    operation,
                    outcome,
                    startedAt
            );
        }
    }

    private void validatePredictionResponse(
            MlApi.FeatureVector request,
            MlModelApi.PredictionResponse response
    ) {

        if (
                !request.serviceName().equals(
                        response.serviceName()
                )

                || !request.windowStart().equals(
                        response.windowStart()
                )

                || !request.windowEnd().equals(
                        response.windowEnd()
                )
        ) {

            throw MlServiceException.protocolError();
        }

        if (
                request.totalLogs() <= 0
                || request.durationSeconds() <= 0
        ) {

            throw MlServiceException.protocolError();
        }

        Map<String, Double> expectedFeatures = Map.of(

                "error_rate",
                request.errorCount()
                        / (double) request.totalLogs(),

                "warning_rate",
                request.warningCount()
                        / (double) request.totalLogs(),

                "logs_per_minute",
                request.totalLogs()
                        * 60.0
                        / request.durationSeconds(),

                "unique_template_ratio",
                request.uniqueMessageTemplates()
                        / (double) request.totalLogs()
        );

        for (
                Map.Entry<String, Double> feature
                : expectedFeatures.entrySet()
        ) {

            Double actual = response.features().get(
                    feature.getKey()
            );

            if (
                    actual == null

                    || !Double.isFinite(actual)

                    || !(
                            Math.abs(
                                    actual - feature.getValue()
                            ) <= FEATURE_TOLERANCE
                    )
            ) {

                throw MlServiceException.protocolError();
            }
        }
    }

    private <T> T execute(
            Supplier<RestClient.ResponseSpec> operation,
            Class<T> responseType
    ) {

        try {

            T response = operation.get()

                    .onStatus(
                            status -> !status.is2xxSuccessful(),

                            (request, errorResponse) -> {

                                throw MlServiceException.httpError(
                                        errorResponse
                                                .getStatusCode()
                                                .value()
                                );
                            }
                    )

                    .body(responseType);

            if (response == null) {

                throw MlServiceException.protocolError();
            }

            return response;

        } catch (ResourceAccessException exception) {

            throw MlServiceException.unavailable();

        } catch (RestClientResponseException exception) {

            throw MlServiceException.httpError(
                    exception.getStatusCode().value()
            );

        } catch (RestClientException exception) {

            throw MlServiceException.protocolError();
        }
    }
}
