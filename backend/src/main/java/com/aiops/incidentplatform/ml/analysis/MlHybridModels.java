package com.aiops.incidentplatform.ml.analysis;

import com.aiops.incidentplatform.ml.config.MlHybridProperties;
import com.aiops.incidentplatform.ml.dto.MlApi;
import com.aiops.incidentplatform.ml.dto.MlModelApi;

import java.util.Objects;

public final class MlHybridModels {

    private MlHybridModels() {
    }

    public enum DetectorStatus {

        DISABLED,
        NORMAL,
        ANOMALOUS,
        INSUFFICIENT_DATA,
        INELIGIBLE,
        HTTP_ERROR,
        UNAVAILABLE,
        PROTOCOL_ERROR,
        FAILED

    }

    public enum Decision {

        ANOMALY_DETECTED,
        NO_ANOMALY_DETECTED,
        INCONCLUSIVE

    }

    public enum Trigger {

        NONE,
        STATISTICAL,
        MODEL,
        BOTH

    }

    public record ModelAssessment(

            DetectorStatus status,

            MlModelApi.PredictionResponse prediction,

            Integer httpStatus

    ) {

        public ModelAssessment {

            Objects.requireNonNull(status);

            boolean successful =
                    status == DetectorStatus.NORMAL
                    || status == DetectorStatus.ANOMALOUS;

            if (successful != (prediction != null)) {
                throw new IllegalArgumentException(
                        "Successful model assessments "
                        + "must contain a prediction"
                );
            }

            if (
                    prediction != null
                    && prediction.isAnomaly()
                        != (status == DetectorStatus.ANOMALOUS)
            ) {
                throw new IllegalArgumentException(
                        "Model status and prediction mismatch"
                );
            }

            if (
                    (status == DetectorStatus.HTTP_ERROR)
                    != (httpStatus != null)
            ) {
                throw new IllegalArgumentException(
                        "HTTP failures must contain a status code"
                );
            }
        }

        public static ModelAssessment predicted(
                MlModelApi.PredictionResponse prediction
        ) {

            return new ModelAssessment(
                    prediction.isAnomaly()
                            ? DetectorStatus.ANOMALOUS
                            : DetectorStatus.NORMAL,
                    prediction,
                    null
            );
        }

        public static ModelAssessment skipped(
                DetectorStatus status
        ) {

            return new ModelAssessment(
                    status,
                    null,
                    null
            );
        }

        public static ModelAssessment httpError(
                int httpStatus
        ) {

            return new ModelAssessment(
                    DetectorStatus.HTTP_ERROR,
                    null,
                    httpStatus
            );
        }
    }

    public record Assessment(

            MlHybridProperties.Mode mode,

            MlApi.FeatureVector current,

            DetectorStatus statisticalStatus,

            ModelAssessment model,

            Decision decision,

            Trigger trigger

    ) {

        public Assessment {

            Objects.requireNonNull(mode);
            Objects.requireNonNull(current);
            Objects.requireNonNull(statisticalStatus);
            Objects.requireNonNull(model);
            Objects.requireNonNull(decision);
            Objects.requireNonNull(trigger);

            boolean anomalous =
                    decision == Decision.ANOMALY_DETECTED;

            if (anomalous != (trigger != Trigger.NONE)) {
                throw new IllegalArgumentException(
                        "Hybrid decision and trigger mismatch"
                );
            }

            if (
                    mode != MlHybridProperties.Mode.HYBRID
                    && (
                        trigger == Trigger.MODEL
                        || trigger == Trigger.BOTH
                    )
            ) {
                throw new IllegalArgumentException(
                        "Model-triggered incidents require hybrid mode"
                );
            }
        }

        public boolean isAnomaly() {

            return decision == Decision.ANOMALY_DETECTED;
        }

        public boolean isConclusive() {

            return decision != Decision.INCONCLUSIVE;
        }
    }
}
