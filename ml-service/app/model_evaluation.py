"""Evaluate trained anomaly detection models."""

import numpy as np

from sklearn.metrics import (
    accuracy_score,
    average_precision_score,
    confusion_matrix,
    f1_score,
    precision_score,
    recall_score,
    roc_auc_score,
)

from app.isolation_forest import IsolationForestModel


def evaluate_model(
    model: IsolationForestModel,
    features: np.ndarray,
    labels: np.ndarray,
) -> dict[str, int | float]:

    labels = np.asarray(labels)

    scores = model.score(features)

    if (
        labels.ndim != 1
        or len(labels) != len(scores)
    ):
        raise ValueError(
            "Evaluation labels must match samples"
        )

    if set(labels.tolist()) != {0, 1}:
        raise ValueError(
            "Evaluation requires both normal "
            "and anomalous samples"
        )

    predictions = (
        scores >= model.threshold
    ).astype(np.int64)

    tn, fp, fn, tp = confusion_matrix(
        labels,
        predictions,
        labels=[0, 1],
    ).ravel()

    return {
        "rows": int(len(labels)),
        "accuracy": float(
            accuracy_score(labels, predictions)
        ),
        "precision": float(
            precision_score(
                labels,
                predictions,
                zero_division=0,
            )
        ),
        "recall": float(
            recall_score(
                labels,
                predictions,
                zero_division=0,
            )
        ),
        "f1_score": float(
            f1_score(
                labels,
                predictions,
                zero_division=0,
            )
        ),
        "roc_auc": float(
            roc_auc_score(labels, scores)
        ),
        "average_precision": float(
            average_precision_score(
                labels,
                scores,
            )
        ),
        "true_positives": int(tp),
        "false_positives": int(fp),
        "true_negatives": int(tn),
        "false_negatives": int(fn),
        "threshold": float(model.threshold),
    }
