"""Isolation Forest training and anomaly inference."""

from dataclasses import dataclass

import numpy as np

from sklearn.ensemble import IsolationForest

from app.ml_features import (
    FEATURE_NAMES,
    MINIMUM_LOG_COUNT,
    MAXIMUM_LOG_COUNT,
    WINDOW_DURATION_SECONDS,
)


MODEL_VERSION = "1.0"

DEFAULT_SEED = 42
DEFAULT_ESTIMATORS = 200


def validate_feature_matrix(
    features: np.ndarray,
) -> np.ndarray:

    matrix = np.asarray(
        features,
        dtype=np.float64,
    )

    if (
        matrix.ndim != 2
        or matrix.shape[1] != len(FEATURE_NAMES)
        or matrix.shape[0] == 0
    ):
        raise ValueError(
            "Expected a non-empty matrix with four features"
        )

    if not np.isfinite(matrix).all():
        raise ValueError(
            "Feature values must be finite"
        )

    if np.any(matrix < 0):
        raise ValueError(
            "Feature values must not be negative"
        )

    error_rates = matrix[:, 0]
    warning_rates = matrix[:, 1]
    log_rates = matrix[:, 2]
    template_ratios = matrix[:, 3]

    if np.any(error_rates + warning_rates > 1 + 1e-12):
        raise ValueError(
            "Combined severity rates must not exceed one"
        )

    duration_minutes = WINDOW_DURATION_SECONDS / 60

    minimum_rate = (
        MINIMUM_LOG_COUNT / duration_minutes
    )

    maximum_rate = (
        MAXIMUM_LOG_COUNT / duration_minutes
    )

    if np.any(
        (log_rates < minimum_rate)
        | (log_rates > maximum_rate)
    ):
        raise ValueError(
            "Log volume is outside the supported range"
        )

    if np.any(
        (template_ratios <= 0)
        | (template_ratios > 1)
    ):
        raise ValueError(
            "Template ratios must be greater than zero "
            "and at most one"
        )

    return matrix


def _validate_labels(
    labels: np.ndarray,
    expected_size: int,
) -> np.ndarray:

    values = np.asarray(labels)

    if (
        values.ndim != 1
        or len(values) != expected_size
    ):
        raise ValueError(
            "Labels must match the number of samples"
        )

    if not np.isin(values, [0, 1]).all():
        raise ValueError(
            "Labels must contain only zero or one"
        )

    return values.astype(np.int64)


@dataclass(frozen=True)
class ThresholdCalibration:

    threshold: float

    precision: float
    recall: float
    f1_score: float

    true_positives: int
    false_positives: int
    true_negatives: int
    false_negatives: int


def calibrate_threshold(
    scores: np.ndarray,
    labels: np.ndarray,
) -> ThresholdCalibration:

    scores = np.asarray(
        scores,
        dtype=np.float64,
    )

    if (
        scores.ndim != 1
        or scores.size == 0
        or not np.isfinite(scores).all()
    ):
        raise ValueError(
            "Expected a non-empty array of finite scores"
        )

    labels = _validate_labels(
        labels,
        len(scores),
    )

    if set(labels.tolist()) != {0, 1}:
        raise ValueError(
            "Validation requires both normal "
            "and anomalous samples"
        )

    best_result = None

    for threshold in np.unique(scores):

        predictions = (
            scores >= threshold
        ).astype(np.int64)

        tp = int(np.sum(
            (predictions == 1) & (labels == 1)
        ))

        fp = int(np.sum(
            (predictions == 1) & (labels == 0)
        ))

        tn = int(np.sum(
            (predictions == 0) & (labels == 0)
        ))

        fn = int(np.sum(
            (predictions == 0) & (labels == 1)
        ))

        precision = (
            tp / (tp + fp)
            if tp + fp else 0.0
        )

        recall = (
            tp / (tp + fn)
            if tp + fn else 0.0
        )

        denominator = 2 * tp + fp + fn

        f1_score = (
            2 * tp / denominator
            if denominator else 0.0
        )

        result = ThresholdCalibration(
            threshold=float(threshold),
            precision=precision,
            recall=recall,
            f1_score=f1_score,
            true_positives=tp,
            false_positives=fp,
            true_negatives=tn,
            false_negatives=fn,
        )

        # Prefer the higher threshold when F1 is tied.
        if best_result is None or (
            result.f1_score,
            result.threshold,
        ) > (
            best_result.f1_score,
            best_result.threshold,
        ):
            best_result = result

    if best_result is None:
        raise RuntimeError(
            "Threshold calibration failed"
        )

    return best_result


@dataclass(frozen=True)
class IsolationForestModel:

    estimator: IsolationForest
    threshold: float

    def score(
        self,
        features: np.ndarray,
    ) -> np.ndarray:

        matrix = validate_feature_matrix(features)

        # Reverse sklearn's score direction:
        # higher values indicate greater abnormality.
        return -self.estimator.score_samples(matrix)

    def predict(
        self,
        features: np.ndarray,
    ) -> np.ndarray:

        scores = self.score(features)

        return (
            scores >= self.threshold
        ).astype(np.int64)


@dataclass(frozen=True)
class TrainingResult:

    model: IsolationForestModel

    calibration: ThresholdCalibration

    training_rows: int
    validation_rows: int

    seed: int
    n_estimators: int


def train_isolation_forest(
    training_features: np.ndarray,
    training_labels: np.ndarray,
    validation_features: np.ndarray,
    validation_labels: np.ndarray,
    *,
    seed: int = DEFAULT_SEED,
    n_estimators: int = DEFAULT_ESTIMATORS,
) -> TrainingResult:

    training_matrix = validate_feature_matrix(
        training_features
    )

    validation_matrix = validate_feature_matrix(
        validation_features
    )

    training_labels = _validate_labels(
        training_labels,
        len(training_matrix),
    )

    validation_labels = _validate_labels(
        validation_labels,
        len(validation_matrix),
    )

    if len(training_matrix) < 2:
        raise ValueError(
            "At least two training samples are required"
        )

    if np.any(training_labels != 0):
        raise ValueError(
            "Training data must contain only normal samples"
        )

    if set(validation_labels.tolist()) != {0, 1}:
        raise ValueError(
            "Validation requires both normal "
            "and anomalous samples"
        )

    if not 0 <= seed <= 2**32 - 1:
        raise ValueError(
            "Seed must be a valid 32-bit unsigned integer"
        )

    if n_estimators <= 0:
        raise ValueError(
            "Number of estimators must be positive"
        )

    estimator = IsolationForest(
        n_estimators=n_estimators,
        max_samples="auto",
        contamination="auto",
        max_features=1.0,
        bootstrap=False,
        random_state=seed,
        n_jobs=1,
    )

    # Only normal observations are used to fit the model.
    estimator.fit(training_matrix)

    validation_scores = -estimator.score_samples(
        validation_matrix
    )

    calibration = calibrate_threshold(
        validation_scores,
        validation_labels,
    )

    model = IsolationForestModel(
        estimator=estimator,
        threshold=calibration.threshold,
    )

    return TrainingResult(
        model=model,
        calibration=calibration,
        training_rows=len(training_matrix),
        validation_rows=len(validation_matrix),
        seed=seed,
        n_estimators=n_estimators,
    )
