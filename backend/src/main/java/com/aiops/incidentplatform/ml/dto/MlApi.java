package com.aiops.incidentplatform.ml.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Request and response contracts for the Python
 * intelligence service.
 */
public final class MlApi {

    private MlApi() {
    }

    public enum MetricStatus {
        NORMAL,
        ANOMALOUS,
        INSUFFICIENT_DATA
    }

    public enum AssessmentStatus {
        NO_ANOMALY_DETECTED,
        ANOMALY_DETECTED,
        INSUFFICIENT_DATA
    }

    public record HealthResponse(
            String status,
            String service,
            String version
    ) {
        public HealthResponse {
            Objects.requireNonNull(status);
            Objects.requireNonNull(service);
            Objects.requireNonNull(version);
        }
    }

    public record LogSample(
            UUID id,
            String serviceName,
            String level,
            String message,

            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant timestamp,

            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant receivedAt
    ) {
        public LogSample {
            Objects.requireNonNull(serviceName);
            Objects.requireNonNull(level);
            Objects.requireNonNull(message);
            Objects.requireNonNull(timestamp);
        }
    }

    public record FeatureExtractionRequest(
            String serviceName,

            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant windowStart,

            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant windowEnd,

            List<LogSample> logs
    ) {
        public FeatureExtractionRequest {
            Objects.requireNonNull(serviceName);
            Objects.requireNonNull(windowStart);
            Objects.requireNonNull(windowEnd);

            logs = List.copyOf(logs);
        }
    }

    public record FeatureVector(
            String serviceName,

            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant windowStart,

            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant windowEnd,

            Double durationSeconds,

            Integer totalLogs,
            Integer errorCount,
            Integer warningCount,

            Double errorRate,
            Double warningRate,
            Double logsPerMinute,

            Integer uniqueMessageTemplates,

            Map<String, Integer> severityCounts
    ) {
        public FeatureVector {
            Objects.requireNonNull(serviceName);
            Objects.requireNonNull(windowStart);
            Objects.requireNonNull(windowEnd);
            Objects.requireNonNull(durationSeconds);
            Objects.requireNonNull(totalLogs);
            Objects.requireNonNull(errorCount);
            Objects.requireNonNull(warningCount);
            Objects.requireNonNull(errorRate);
            Objects.requireNonNull(warningRate);
            Objects.requireNonNull(logsPerMinute);
            Objects.requireNonNull(uniqueMessageTemplates);

            severityCounts = Map.copyOf(severityCounts);
        }
    }

    public record AnomalyDetectionRequest(
            List<FeatureVector> baseline,
            FeatureVector current
    ) {
        public AnomalyDetectionRequest {
            baseline = List.copyOf(baseline);

            Objects.requireNonNull(current);
        }
    }

    public record MetricAssessment(
            String metric,
            MetricStatus status,
            Double currentValue,
            Integer baselineSamples,
            Double baselineMean,
            Double baselineStdDev,
            Double delta,
            Double zScore,
            Double minimumIncrease,
            String reason
    ) {
        public MetricAssessment {
            Objects.requireNonNull(metric);
            Objects.requireNonNull(status);
            Objects.requireNonNull(currentValue);
            Objects.requireNonNull(baselineSamples);
            Objects.requireNonNull(minimumIncrease);
            Objects.requireNonNull(reason);
        }
    }

    public record AnomalyDetectionResponse(
            String serviceName,
            AssessmentStatus status,
            Boolean isAnomaly,
            Boolean assessmentComplete,
            Double zThreshold,
            FeatureVector current,
            List<MetricAssessment> assessments
    ) {
        public AnomalyDetectionResponse {
            Objects.requireNonNull(serviceName);
            Objects.requireNonNull(status);
            Objects.requireNonNull(isAnomaly);
            Objects.requireNonNull(assessmentComplete);
            Objects.requireNonNull(zThreshold);
            Objects.requireNonNull(current);

            assessments = List.copyOf(assessments);
        }
    }
}
