package com.aiops.incidentplatform.ml.analysis;

import com.aiops.incidentplatform.ml.dto.MlApi;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

public final class MlAnalysisModels {

    private MlAnalysisModels() {
    }

    public enum Outcome {

        ASSESSED,
        NO_CURRENT_LOGS,
        INSUFFICIENT_HISTORY,
        WINDOW_LIMIT_EXCEEDED,
        ANALYSIS_LIMIT_EXCEEDED,
        ML_HTTP_ERROR,
        ML_UNAVAILABLE,
        ML_PROTOCOL_ERROR,
        ANALYSIS_FAILED

    }

    public record Discovery(

            List<String> serviceNames,

            boolean serviceLimitExceeded

    ) {

        public Discovery {

            serviceNames = List.copyOf(
                    serviceNames
            );
        }
    }

    public record WindowSnapshot(

            List<MlApi.FeatureExtractionRequest> baseline,

            MlApi.FeatureExtractionRequest current

    ) {

        public WindowSnapshot {

            baseline = List.copyOf(
                    baseline
            );

            Objects.requireNonNull(current);
        }
    }

    public record ServiceResult(

            String serviceName,

            Outcome outcome,

            MlApi.AnomalyDetectionResponse assessment,

            Integer httpStatus,

            MlHybridModels.Assessment hybridAssessment

    ) {

        public ServiceResult {

            Objects.requireNonNull(serviceName);
            Objects.requireNonNull(outcome);

            if (
                    outcome == Outcome.ASSESSED
                    && assessment == null
            ) {
                throw new IllegalArgumentException(
                        "Assessed results must contain an assessment"
                );
            }

            if (
                    outcome != Outcome.ASSESSED
                    && assessment != null
            ) {
                throw new IllegalArgumentException(
                        "Unsuccessful results cannot contain an assessment"
                );
            }

            if (hybridAssessment != null) {

                if (
                        !serviceName.equals(
                                hybridAssessment.current()
                                        .serviceName()
                        )
                ) {
                    throw new IllegalArgumentException(
                            "Hybrid assessment service mismatch"
                    );
                }

                if (
                        assessment != null
                        && !assessment.current().equals(
                                hybridAssessment.current()
                        )
                ) {
                    throw new IllegalArgumentException(
                            "Hybrid assessment feature mismatch"
                    );
                }
            }
        }

        public ServiceResult(
                String serviceName,
                Outcome outcome,
                MlApi.AnomalyDetectionResponse assessment,
                Integer httpStatus
        ) {

            this(
                    serviceName,
                    outcome,
                    assessment,
                    httpStatus,
                    null
            );
        }

        public static ServiceResult assessed(
                String serviceName,
                MlApi.AnomalyDetectionResponse assessment
        ) {

            return new ServiceResult(
                    serviceName,
                    Outcome.ASSESSED,
                    assessment,
                    null
            );
        }

        public static ServiceResult skipped(
                String serviceName,
                Outcome outcome
        ) {

            return new ServiceResult(
                    serviceName,
                    outcome,
                    null,
                    null
            );
        }

        public static ServiceResult httpError(
                String serviceName,
                Integer status
        ) {

            return new ServiceResult(
                    serviceName,
                    Outcome.ML_HTTP_ERROR,
                    null,
                    status
            );
        }

        public ServiceResult withHybridAssessment(
                MlHybridModels.Assessment hybrid
        ) {

            return new ServiceResult(
                    serviceName,
                    outcome,
                    assessment,
                    httpStatus,
                    Objects.requireNonNull(hybrid)
            );
        }
    }

    public record RunResult(

            Instant windowStart,

            Instant windowEnd,

            boolean serviceLimitExceeded,

            List<ServiceResult> results

    ) {

        public RunResult {

            Objects.requireNonNull(windowStart);
            Objects.requireNonNull(windowEnd);

            results = List.copyOf(
                    results
            );
        }
    }
}
