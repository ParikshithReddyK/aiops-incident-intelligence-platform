"""Dataset validation and Isolation Forest training CLI."""

import argparse
import csv
import hashlib
import io
import json

from dataclasses import asdict, dataclass
from pathlib import Path

import numpy as np

from app.isolation_forest import (
    DEFAULT_ESTIMATORS,
    DEFAULT_SEED,
    MODEL_VERSION,
    TrainingResult,
    train_isolation_forest,
    validate_feature_matrix,
)

from app.ml_features import (
    FEATURE_NAMES,
    FEATURE_SCHEMA_VERSION,
    WINDOW_DURATION_SECONDS,
)

from app.synthetic_dataset import (
    ANOMALY_SCENARIOS,
    CSV_FIELDS,
    DATASET_VERSION,
)


@dataclass(frozen=True)
class DatasetSplit:

    features: np.ndarray
    labels: np.ndarray


def load_dataset_split(
    data_dir: Path,
    split_name: str,
) -> DatasetSplit:

    if split_name not in {
        "train",
        "validation",
        "test",
    }:
        raise ValueError(
            f"Unsupported dataset split: {split_name}"
        )

    manifest_path = data_dir / "manifest.json"

    manifest = json.loads(
        manifest_path.read_text(
            encoding="utf-8"
        )
    )

    if manifest.get(
        "dataset_version"
    ) != DATASET_VERSION:
        raise ValueError(
            "Unsupported dataset version"
        )

    if manifest.get(
        "feature_schema_version"
    ) != FEATURE_SCHEMA_VERSION:
        raise ValueError(
            "Feature schema version mismatch"
        )

    if manifest.get(
        "feature_names"
    ) != list(FEATURE_NAMES):
        raise ValueError(
            "Feature ordering mismatch"
        )

    if manifest.get(
        "window_duration_seconds"
    ) != WINDOW_DURATION_SECONDS:
        raise ValueError(
            "Window duration mismatch"
        )

    if manifest.get("synthetic") is not True:
        raise ValueError(
            "Expected a synthetic training dataset"
        )

    split_metadata = manifest.get(
        "splits", {}
    ).get(split_name)

    if not split_metadata:
        raise ValueError(
            f"Missing split metadata: {split_name}"
        )

    expected_filename = f"{split_name}.csv"

    if split_metadata.get(
        "file"
    ) != expected_filename:
        raise ValueError(
            "Unexpected dataset filename"
        )

    csv_path = data_dir / expected_filename

    raw_content = csv_path.read_bytes()

    actual_checksum = hashlib.sha256(
        raw_content
    ).hexdigest()

    if actual_checksum != split_metadata.get("sha256"):
        raise ValueError(
            f"Dataset checksum mismatch: {split_name}"
        )

    feature_rows = []
    labels = []

    with io.StringIO(
        raw_content.decode("utf-8"),
        newline="",
    ) as handle:

        reader = csv.DictReader(handle)

        if tuple(
            reader.fieldnames or []
        ) != CSV_FIELDS:
            raise ValueError(
                "Unexpected CSV column ordering"
            )

        for line_number, row in enumerate(
            reader,
            start=2,
        ):

            try:
                if (
                    None in row
                    or any(
                        value is None
                        for value in row.values()
                    )
                ):
                    raise ValueError(
                        "Invalid CSV row"
                    )

                if not row["service_name"].strip():
                    raise ValueError(
                        "Missing service name"
                    )

                label = int(row["label"])

                if label not in {0, 1}:
                    raise ValueError(
                        "Invalid anomaly label"
                    )

                scenario = row["scenario"]

                if scenario not in (
                    "normal",
                    *ANOMALY_SCENARIOS,
                ):
                    raise ValueError(
                        "Unsupported anomaly scenario"
                    )

                if label != int(
                    scenario != "normal"
                ):
                    raise ValueError(
                        "Label and scenario mismatch"
                    )

                features = [
                    float(row[name])
                    for name in FEATURE_NAMES
                ]

            except (
                KeyError,
                TypeError,
                ValueError,
            ) as exc:

                raise ValueError(
                    f"Invalid row {line_number} "
                    f"in {split_name}: {exc}"
                ) from exc

            feature_rows.append(features)
            labels.append(label)

    if len(feature_rows) != split_metadata.get("rows"):
        raise ValueError(
            "Dataset row count mismatch"
        )

    matrix = validate_feature_matrix(
        np.asarray(
            feature_rows,
            dtype=np.float64,
        )
    )

    label_array = np.asarray(
        labels,
        dtype=np.int64,
    )

    if int(np.sum(label_array == 0)) != (
        split_metadata.get("normal")
    ):
        raise ValueError(
            "Normal sample count mismatch"
        )

    if int(np.sum(label_array == 1)) != (
        split_metadata.get("anomalous")
    ):
        raise ValueError(
            "Anomalous sample count mismatch"
        )

    return DatasetSplit(
        features=matrix,
        labels=label_array,
    )


def train_from_dataset(
    data_dir: Path,
    *,
    seed: int = DEFAULT_SEED,
    n_estimators: int = DEFAULT_ESTIMATORS,
) -> TrainingResult:

    training = load_dataset_split(
        data_dir,
        "train",
    )

    validation = load_dataset_split(
        data_dir,
        "validation",
    )

    # Test data is deliberately not loaded.
    return train_isolation_forest(
        training_features=training.features,
        training_labels=training.labels,
        validation_features=validation.features,
        validation_labels=validation.labels,
        seed=seed,
        n_estimators=n_estimators,
    )


def main() -> None:

    parser = argparse.ArgumentParser(
        description="Train an Isolation Forest model"
    )

    parser.add_argument(
        "--data-dir",
        type=Path,
        default=Path("data/generated"),
    )

    parser.add_argument(
        "--seed",
        type=int,
        default=DEFAULT_SEED,
    )

    parser.add_argument(
        "--trees",
        type=int,
        default=DEFAULT_ESTIMATORS,
    )

    args = parser.parse_args()

    result = train_from_dataset(
        data_dir=args.data_dir,
        seed=args.seed,
        n_estimators=args.trees,
    )

    summary = {
        "algorithm": "IsolationForest",
        "model_version": MODEL_VERSION,
        "feature_schema_version": (
            FEATURE_SCHEMA_VERSION
        ),
        "feature_names": list(FEATURE_NAMES),
        "seed": result.seed,
        "n_estimators": result.n_estimators,
        "training_rows": result.training_rows,
        "validation_rows": result.validation_rows,
        "test_data_accessed": False,
        "validation_calibration": asdict(
            result.calibration
        ),
    }

    print(
        json.dumps(
            summary,
            indent=2,
        )
    )


if __name__ == "__main__":
    main()
