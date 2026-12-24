package com.aiops.incidentplatform.ml.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * API contracts for trained machine learning models.
 */
public final class MlModelApi {

    public static final String ALGORITHM =
            "IsolationForest";

    public static final String FEATURE_SCHEMA_VERSION =
            "1.0";

    public static final List<String> FEATURE_NAMES =
            List.of(
                    "error_rate",
                    "warning_rate",
                    "logs_per_minute",
                    "unique_template_ratio"
            );

    private MlModelApi() {
    }

    public record EvaluationMetrics(

            Integer rows,

            Double accuracy,
            Double precision,
            Double recall,

            @JsonProperty("f1_score")
            Double f1Score,

            @JsonProperty("roc_auc")
            Double rocAuc,

            @JsonProperty("average_precision")
            Double averagePrecision,

            @JsonProperty("true_positives")
            Integer truePositives,

            @JsonProperty("false_positives")
            Integer falsePositives,

            @JsonProperty("true_negatives")
            Integer trueNegatives,

            @JsonProperty("false_negatives")
            Integer falseNegatives,

            Double threshold

    ) {

        public EvaluationMetrics {

            requirePositive(rows, "Evaluation rows");

            requireUnitInterval(accuracy, "Accuracy");
            requireUnitInterval(precision, "Precision");
            requireUnitInterval(recall, "Recall");
            requireUnitInterval(f1Score, "F1 score");
            requireUnitInterval(rocAuc, "ROC-AUC");

            requireUnitInterval(
                    averagePrecision,
                    "Average precision"
            );

            requireUnitInterval(
                    threshold,
                    "Threshold"
            );

            requireNonNegative(
                    truePositives,
                    "True positives"
            );

            requireNonNegative(
                    falsePositives,
                    "False positives"
            );

            requireNonNegative(
                    trueNegatives,
                    "True negatives"
            );

            requireNonNegative(
                    falseNegatives,
                    "False negatives"
            );

            long total =
                    (long) truePositives
                    + falsePositives
                    + trueNegatives
                    + falseNegatives;

            if (total != rows.longValue()) {
                throw new IllegalArgumentException(
                        "Confusion matrix does not "
                        + "match evaluation row count"
                );
            }
        }
    }

    public record ModelInformationResponse(

            String algorithm,

            String modelVersion,

            String featureSchemaVersion,

            List<String> featureNames,

            Double threshold,

            Integer trainingRows,

            Integer validationRows,

            Integer testRows,

            EvaluationMetrics testMetrics

    ) {

        public ModelInformationResponse {

            validateModelIdentity(
                    algorithm,
                    modelVersion,
                    featureSchemaVersion
            );

            featureNames = List.copyOf(featureNames);

            if (!FEATURE_NAMES.equals(featureNames)) {
                throw new IllegalArgumentException(
                        "Unsupported model feature ordering"
                );
            }

            requireUnitInterval(
                    threshold,
                    "Threshold"
            );

            requirePositive(
                    trainingRows,
                    "Training rows"
            );

            requirePositive(
                    validationRows,
                    "Validation rows"
            );

            requirePositive(
                    testRows,
                    "Test rows"
            );

            Objects.requireNonNull(testMetrics);

            if (!testRows.equals(testMetrics.rows())) {
                throw new IllegalArgumentException(
                        "Test row count mismatch"
                );
            }

            if (
                    Double.compare(
                            threshold,
                            testMetrics.threshold()
                    ) != 0
            ) {
                throw new IllegalArgumentException(
                        "Model threshold mismatch"
                );
            }
        }
    }

    public record PredictionResponse(

            String serviceName,

            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant windowStart,

            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant windowEnd,

            String algorithm,

            String modelVersion,

            String featureSchemaVersion,

            Double anomalyScore,

            Double threshold,

            Boolean isAnomaly,

            Map<String, Double> features

    ) {

        public PredictionResponse {

            requireText(
                    serviceName,
                    "Service name"
            );

            Objects.requireNonNull(windowStart);
            Objects.requireNonNull(windowEnd);

            if (!windowEnd.isAfter(windowStart)) {
                throw new IllegalArgumentException(
                        "Invalid prediction window"
                );
            }

            validateModelIdentity(
                    algorithm,
                    modelVersion,
                    featureSchemaVersion
            );

            requireUnitInterval(
                    anomalyScore,
                    "Anomaly score"
            );

            requireUnitInterval(
                    threshold,
                    "Threshold"
            );

            Objects.requireNonNull(isAnomaly);

            if (
                    isAnomaly
                    != (anomalyScore >= threshold)
            ) {
                throw new IllegalArgumentException(
                        "Prediction classification "
                        + "does not match score and threshold"
                );
            }

            features = Map.copyOf(features);

            if (
                    !features.keySet().equals(
                            Set.copyOf(FEATURE_NAMES)
                    )
            ) {
                throw new IllegalArgumentException(
                        "Unexpected model feature names"
                );
            }

            requireUnitInterval(
                    features.get("error_rate"),
                    "Error rate"
            );

            requireUnitInterval(
                    features.get("warning_rate"),
                    "Warning rate"
            );

            requireUnitInterval(
                    features.get("unique_template_ratio"),
                    "Unique template ratio"
            );

            double errorRate =
                    features.get("error_rate");

            double warningRate =
                    features.get("warning_rate");

            if (
                    errorRate + warningRate
                    > 1.0 + 1e-12
            ) {
                throw new IllegalArgumentException(
                        "Invalid combined severity rates"
                );
            }

            double templateRatio =
                    features.get(
                            "unique_template_ratio"
                    );

            if (templateRatio <= 0) {
                throw new IllegalArgumentException(
                        "Template ratio must be positive"
                );
            }

            double logRate =
                    features.get("logs_per_minute");

            if (
                    !Double.isFinite(logRate)
                    || logRate < 2.0
                    || logRate > 1000.0
            ) {
                throw new IllegalArgumentException(
                        "Unsupported model log rate"
                );
            }
        }
    }

    private static void validateModelIdentity(
            String algorithm,
            String modelVersion,
            String featureSchemaVersion
    ) {

        if (!ALGORITHM.equals(algorithm)) {
            throw new IllegalArgumentException(
                    "Unsupported model algorithm"
            );
        }

        requireText(
                modelVersion,
                "Model version"
        );

        if (
                !FEATURE_SCHEMA_VERSION.equals(
                        featureSchemaVersion
                )
        ) {
            throw new IllegalArgumentException(
                    "Unsupported model feature schema"
            );
        }
    }

    private static void requireText(
            String value,
            String field
    ) {

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    field + " must not be blank"
            );
        }
    }

    private static void requireUnitInterval(
            Double value,
            String field
    ) {

        if (
                value == null
                || !Double.isFinite(value)
                || value < 0.0
                || value > 1.0
        ) {
            throw new IllegalArgumentException(
                    field + " must be between zero and one"
            );
        }
    }

    private static void requirePositive(
            Integer value,
            String field
    ) {

        if (value == null || value <= 0) {
            throw new IllegalArgumentException(
                    field + " must be positive"
            );
        }
    }

    private static void requireNonNegative(
            Integer value,
            String field
    ) {

        if (value == null || value < 0) {
            throw new IllegalArgumentException(
                    field + " must not be negative"
            );
        }
    }
}
