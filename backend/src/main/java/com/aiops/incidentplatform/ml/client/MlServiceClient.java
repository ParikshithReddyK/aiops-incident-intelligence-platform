package com.aiops.incidentplatform.ml.client;

import com.aiops.incidentplatform.ml.dto.MlApi;
import com.aiops.incidentplatform.ml.exception.MlServiceException;

import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Synchronous HTTP client for the independent
 * Python intelligence service.
 */
public final class MlServiceClient {

    private static final String HEALTH_PATH =
            "/health";

    private static final String FEATURE_EXTRACTION_PATH =
            "/api/v1/features/extract";

    private static final String ANOMALY_DETECTION_PATH =
            "/api/v1/anomalies/detect";

    private final RestClient restClient;

    public MlServiceClient(
            RestClient restClient
    ) {
        this.restClient = Objects.requireNonNull(
                restClient
        );
    }

    public MlApi.HealthResponse health() {

        return execute(
                () -> restClient.get()
                        .uri(HEALTH_PATH)
                        .accept(MediaType.APPLICATION_JSON)
                        .retrieve(),

                MlApi.HealthResponse.class
        );
    }

    public MlApi.FeatureVector extractFeatures(
            MlApi.FeatureExtractionRequest request
    ) {

        Objects.requireNonNull(request);

        return execute(
                () -> restClient.post()
                        .uri(FEATURE_EXTRACTION_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .body(request)
                        .retrieve(),

                MlApi.FeatureVector.class
        );
    }

    public MlApi.AnomalyDetectionResponse detectAnomalies(
            MlApi.AnomalyDetectionRequest request
    ) {

        Objects.requireNonNull(request);

        return execute(
                () -> restClient.post()
                        .uri(ANOMALY_DETECTION_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .body(request)
                        .retrieve(),

                MlApi.AnomalyDetectionResponse.class
        );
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
