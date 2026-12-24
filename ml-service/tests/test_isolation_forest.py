import json
import shutil

import numpy as np
import pytest

from app.isolation_forest import (
    calibrate_threshold,
    train_isolation_forest,
)

from app.synthetic_dataset import write_dataset

from app.train_model import (
    load_dataset_split,
    train_from_dataset,
)


@pytest.fixture(scope="module")
def dataset_dir(tmp_path_factory):

    directory = tmp_path_factory.mktemp(
        "isolation_forest_dataset"
    )

    write_dataset(
        output_dir=directory,
        seed=42,
    )

    return directory


@pytest.fixture(scope="module")
def trained_result(dataset_dir):

    return train_from_dataset(
        data_dir=dataset_dir,
        seed=42,
        n_estimators=200,
    )


def test_training_and_validation_datasets(
    dataset_dir,
):
    train = load_dataset_split(
        dataset_dir,
        "train",
    )

    validation = load_dataset_split(
        dataset_dir,
        "validation",
    )

    assert train.features.shape == (2000, 4)

    assert validation.features.shape == (300, 4)

    assert np.all(train.labels == 0)

    assert np.sum(validation.labels == 1) == 60


def test_model_training_configuration(
    trained_result,
):
    assert trained_result.training_rows == 2000
    assert trained_result.validation_rows == 300

    assert trained_result.seed == 42
    assert trained_result.n_estimators == 200

    estimator = trained_result.model.estimator

    assert len(estimator.estimators_) == 200
    assert estimator.n_features_in_ == 4

    assert np.isfinite(
        trained_result.model.threshold
    )


def test_threshold_calibration_perfect_separation():

    scores = np.array([
        0.10, 0.20, 0.70, 0.80
    ])

    labels = np.array([
        0, 0, 1, 1
    ])

    result = calibrate_threshold(
        scores,
        labels,
    )

    assert result.threshold == pytest.approx(0.70)

    assert result.precision == 1.0
    assert result.recall == 1.0
    assert result.f1_score == 1.0

    assert result.true_positives == 2
    assert result.true_negatives == 2

    assert result.false_positives == 0
    assert result.false_negatives == 0


def test_threshold_tie_prefers_higher_threshold():

    scores = np.array([
        0.10, 0.20, 0.30, 0.40
    ])

    labels = np.array([
        1, 0, 0, 1
    ])

    result = calibrate_threshold(
        scores,
        labels,
    )

    assert result.threshold == pytest.approx(0.40)

    assert result.precision == 1.0
    assert result.recall == 0.5


def test_calibration_requires_both_classes():

    with pytest.raises(
        ValueError,
        match="both normal and anomalous",
    ):
        calibrate_threshold(
            np.array([0.1, 0.2, 0.3]),
            np.array([0, 0, 0]),
        )


def test_training_rejects_anomalous_samples(
    dataset_dir,
):
    train = load_dataset_split(
        dataset_dir,
        "train",
    )

    validation = load_dataset_split(
        dataset_dir,
        "validation",
    )

    invalid_labels = train.labels.copy()

    invalid_labels[0] = 1

    with pytest.raises(
        ValueError,
        match="only normal samples",
    ):
        train_isolation_forest(
            train.features,
            invalid_labels,
            validation.features,
            validation.labels,
        )


def test_anomalies_receive_higher_scores(
    trained_result,
    dataset_dir,
):
    validation = load_dataset_split(
        dataset_dir,
        "validation",
    )

    scores = trained_result.model.score(
        validation.features
    )

    normal_scores = scores[
        validation.labels == 0
    ]

    anomaly_scores = scores[
        validation.labels == 1
    ]

    assert np.isfinite(scores).all()

    assert (
        np.median(anomaly_scores)
        > np.median(normal_scores)
    )


def test_predictions_match_calibration(
    trained_result,
    dataset_dir,
):
    validation = load_dataset_split(
        dataset_dir,
        "validation",
    )

    predictions = trained_result.model.predict(
        validation.features
    )

    labels = validation.labels

    calibration = trained_result.calibration

    assert set(predictions.tolist()) <= {0, 1}

    assert int(np.sum(
        (predictions == 1) & (labels == 1)
    )) == calibration.true_positives

    assert int(np.sum(
        (predictions == 1) & (labels == 0)
    )) == calibration.false_positives

    assert int(np.sum(
        (predictions == 0) & (labels == 0)
    )) == calibration.true_negatives

    assert int(np.sum(
        (predictions == 0) & (labels == 1)
    )) == calibration.false_negatives


def test_training_is_reproducible(
    trained_result,
    dataset_dir,
):
    repeated = train_from_dataset(
        dataset_dir,
        seed=42,
        n_estimators=200,
    )

    validation = load_dataset_split(
        dataset_dir,
        "validation",
    )

    first_scores = trained_result.model.score(
        validation.features
    )

    repeated_scores = repeated.model.score(
        validation.features
    )

    np.testing.assert_allclose(
        first_scores,
        repeated_scores,
        rtol=0,
        atol=1e-12,
    )

    assert repeated.calibration == (
        trained_result.calibration
    )


def test_model_rejects_nonfinite_features(
    trained_result,
):
    invalid_features = np.array([
        [np.nan, 0.1, 30.0, 0.1]
    ])

    with pytest.raises(
        ValueError,
        match="finite",
    ):
        trained_result.model.score(
            invalid_features
        )


def test_model_rejects_wrong_feature_count(
    trained_result,
):
    invalid_features = np.array([
        [0.1, 0.2, 30.0]
    ])

    with pytest.raises(
        ValueError,
        match="four features",
    ):
        trained_result.model.predict(
            invalid_features
        )


def test_training_does_not_require_test_dataset(
    dataset_dir,
    tmp_path,
):
    for filename in (
        "train.csv",
        "validation.csv",
        "manifest.json",
    ):
        shutil.copy2(
            dataset_dir / filename,
            tmp_path / filename,
        )

    assert not (
        tmp_path / "test.csv"
    ).exists()

    result = train_from_dataset(
        tmp_path,
        n_estimators=10,
    )

    assert result.training_rows == 2000
    assert result.validation_rows == 300


def test_corrupted_dataset_is_rejected(
    dataset_dir,
    tmp_path,
):
    shutil.copytree(
        dataset_dir,
        tmp_path,
        dirs_exist_ok=True,
    )

    training_file = tmp_path / "train.csv"

    with training_file.open("ab") as handle:
        handle.write(b"\n")

    with pytest.raises(
        ValueError,
        match="checksum mismatch",
    ):
        load_dataset_split(
            tmp_path,
            "train",
        )


def test_incompatible_feature_order_is_rejected(
    dataset_dir,
    tmp_path,
):
    shutil.copytree(
        dataset_dir,
        tmp_path,
        dirs_exist_ok=True,
    )

    manifest_path = tmp_path / "manifest.json"

    manifest = json.loads(
        manifest_path.read_text(
            encoding="utf-8"
        )
    )

    manifest["feature_names"].reverse()

    manifest_path.write_text(
        json.dumps(manifest),
        encoding="utf-8",
    )

    with pytest.raises(
        ValueError,
        match="Feature ordering mismatch",
    ):
        load_dataset_split(
            tmp_path,
            "train",
        )
