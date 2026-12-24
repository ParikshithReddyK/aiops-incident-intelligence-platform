import csv
import hashlib
import json
import math

from collections import Counter

import pytest

from app.ml_features import (
    FEATURE_NAMES,
    WINDOW_DURATION_SECONDS,
    feature_values,
)
from app.synthetic_dataset import (
    ANOMALY_SCENARIOS,
    CSV_FIELDS,
    generate_dataset,
    write_dataset,
)


@pytest.fixture(scope="module")
def dataset():
    return generate_dataset(seed=42)


def test_expected_dataset_sizes(dataset):

    assert len(dataset["train"]) == 2000
    assert len(dataset["validation"]) == 300
    assert len(dataset["test"]) == 400


def test_training_contains_only_normal_samples(
    dataset,
):
    assert all(
        row.label == 0
        and row.scenario == "normal"
        for row in dataset["train"]
    )


def test_validation_label_distribution(dataset):

    labels = Counter(
        row.label
        for row in dataset["validation"]
    )

    assert labels[0] == 240
    assert labels[1] == 60


def test_test_label_distribution(dataset):

    labels = Counter(
        row.label
        for row in dataset["test"]
    )

    assert labels[0] == 320
    assert labels[1] == 80


def test_all_anomaly_scenarios_are_represented(
    dataset,
):
    for split in ("validation", "test"):

        scenarios = {
            row.scenario
            for row in dataset[split]
            if row.label == 1
        }

        assert scenarios == set(
            ANOMALY_SCENARIOS
        )


def test_dataset_is_reproducible(dataset):

    repeated = generate_dataset(seed=42)

    for split in dataset:
        assert [
            row.to_csv_row()
            for row in dataset[split]
        ] == [
            row.to_csv_row()
            for row in repeated[split]
        ]


def test_different_seed_changes_dataset(dataset):

    different = generate_dataset(seed=43)

    assert [
        row.to_csv_row()
        for row in dataset["train"][:20]
    ] != [
        row.to_csv_row()
        for row in different["train"][:20]
    ]


def test_temporal_splits_do_not_overlap(dataset):

    train = dataset["train"]
    validation = dataset["validation"]
    test = dataset["test"]

    assert (
        train[-1].vector.window_end
        <= validation[0].vector.window_start
    )

    assert (
        validation[-1].vector.window_end
        <= test[0].vector.window_start
    )

    windows = [
        row.vector.window_start
        for rows in dataset.values()
        for row in rows
    ]

    assert len(windows) == len(set(windows))


def test_all_generated_vectors_are_valid(dataset):

    for rows in dataset.values():
        for row in rows:

            vector = row.vector

            assert (
                vector.duration_seconds
                == WINDOW_DURATION_SECONDS
            )

            assert (
                sum(vector.severity_counts.values())
                == vector.total_logs
            )

            assert (
                vector.error_count
                + vector.warning_count
                <= vector.total_logs
            )

            assert (
                1
                <= vector.unique_message_templates
                <= vector.total_logs
            )

            values = feature_values(vector)

            assert len(values) == len(FEATURE_NAMES)

            assert all(
                math.isfinite(value)
                for value in values
            )

            assert all(
                value >= 0
                for value in values
            )


def test_shared_feature_order_and_calculation(
    dataset,
):
    vector = dataset["train"][0].vector

    assert FEATURE_NAMES == (
        "error_rate",
        "warning_rate",
        "logs_per_minute",
        "unique_template_ratio",
    )

    assert feature_values(vector) == pytest.approx(
        (
            vector.error_count / vector.total_logs,
            vector.warning_count / vector.total_logs,
            vector.total_logs / 5,
            (
                vector.unique_message_templates
                / vector.total_logs
            ),
        )
    )


def test_rejects_insufficient_logs(dataset):

    vector = dataset["train"][0].vector.model_copy(
        update={"total_logs": 9}
    )

    with pytest.raises(
        ValueError,
        match="between 10 and 5000",
    ):
        feature_values(vector)


def test_rejects_unsupported_window(dataset):

    vector = dataset["train"][0].vector.model_copy(
        update={"duration_seconds": 60}
    )

    with pytest.raises(
        ValueError,
        match="five-minute window",
    ):
        feature_values(vector)


def test_rejects_invalid_severity_counts(dataset):

    original = dataset["train"][0].vector

    vector = original.model_copy(
        update={
            "error_count": original.total_logs + 1
        }
    )

    with pytest.raises(
        ValueError,
        match="exceed total logs",
    ):
        feature_values(vector)


def test_negative_seed_is_rejected():

    with pytest.raises(
        ValueError,
        match="Seed must not be negative",
    ):
        generate_dataset(seed=-1)


def test_csv_files_and_manifest(tmp_path):

    manifest = write_dataset(
        output_dir=tmp_path,
        seed=42,
    )

    saved_manifest = json.loads(
        (tmp_path / "manifest.json").read_text(
            encoding="utf-8"
        )
    )

    assert saved_manifest == manifest
    assert manifest["synthetic"] is True
    assert manifest["seed"] == 42

    assert manifest["feature_names"] == list(
        FEATURE_NAMES
    )

    for details in manifest["splits"].values():

        csv_path = tmp_path / details["file"]

        with csv_path.open(
            encoding="utf-8",
            newline="",
        ) as handle:

            reader = csv.DictReader(handle)

            assert tuple(reader.fieldnames) == CSV_FIELDS

            rows = list(reader)

        assert len(rows) == details["rows"]

        checksum = hashlib.sha256(
            csv_path.read_bytes()
        ).hexdigest()

        assert checksum == details["sha256"]


def test_generated_artifacts_are_reproducible(
    tmp_path,
):
    first = tmp_path / "first"
    second = tmp_path / "second"

    write_dataset(first, seed=42)
    write_dataset(second, seed=42)

    for filename in (
        "train.csv",
        "validation.csv",
        "test.csv",
        "manifest.json",
    ):
        assert (
            (first / filename).read_bytes()
            == (second / filename).read_bytes()
        )
