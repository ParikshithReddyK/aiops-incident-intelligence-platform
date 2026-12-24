"""Persist and load trusted Isolation Forest artifacts."""

import hashlib
import io
import json
import sys

from dataclasses import asdict, dataclass
from importlib.metadata import version
from pathlib import Path
from tempfile import TemporaryDirectory

import joblib

from sklearn.ensemble import IsolationForest
from sklearn.utils.validation import check_is_fitted

from app.isolation_forest import (
    MODEL_VERSION,
    IsolationForestModel,
    TrainingResult,
)

from app.ml_features import (
    FEATURE_NAMES,
    FEATURE_SCHEMA_VERSION,
)


ARTIFACT_SCHEMA_VERSION = "1.0"

MODEL_FILENAME = "estimator.joblib"
METADATA_FILENAME = "metadata.json"


@dataclass(frozen=True)
class ModelBundle:

    model: IsolationForestModel
    metadata: dict


def runtime_versions() -> dict[str, str]:

    return {
        "python": (
            f"{sys.version_info.major}."
            f"{sys.version_info.minor}"
        ),
        "numpy": version("numpy"),
        "scipy": version("scipy"),
        "scikit-learn": version("scikit-learn"),
        "joblib": version("joblib"),
    }


def sha256_bytes(content: bytes) -> str:

    return hashlib.sha256(content).hexdigest()


def save_model_bundle(
    output_dir: Path,
    result: TrainingResult,
    test_metrics: dict,
    dataset_manifest_sha256: str,
) -> dict:

    output_dir = Path(output_dir)

    if output_dir.exists():
        raise FileExistsError(
            f"Model directory already exists: {output_dir}"
        )

    output_dir.parent.mkdir(
        parents=True,
        exist_ok=True,
    )

    metadata = {
        "artifact_schema_version": (
            ARTIFACT_SCHEMA_VERSION
        ),
        "algorithm": "IsolationForest",
        "model_version": MODEL_VERSION,
        "feature_schema_version": (
            FEATURE_SCHEMA_VERSION
        ),
        "feature_names": list(FEATURE_NAMES),
        "threshold": result.model.threshold,
        "seed": result.seed,
        "n_estimators": result.n_estimators,
        "training_rows": result.training_rows,
        "validation_rows": result.validation_rows,
        "test_rows": test_metrics["rows"],
        "validation_calibration": asdict(
            result.calibration
        ),
        "test_metrics": test_metrics,
        "dataset_manifest_sha256": (
            dataset_manifest_sha256
        ),
        "environment": runtime_versions(),
        "synthetic_dataset": True,
    }

    # Stage both files before publishing the directory.
    with TemporaryDirectory(
        prefix=".model-staging-",
        dir=output_dir.parent,
    ) as temporary:

        staging_dir = Path(temporary) / "bundle"

        staging_dir.mkdir()

        model_path = staging_dir / MODEL_FILENAME

        joblib.dump(
            result.model.estimator,
            model_path,
            compress=3,
        )

        metadata["estimator_sha256"] = sha256_bytes(
            model_path.read_bytes()
        )

        metadata_path = (
            staging_dir / METADATA_FILENAME
        )

        metadata_path.write_text(
            json.dumps(
                metadata,
                indent=2,
                sort_keys=True,
                allow_nan=False,
            ) + "\n",
            encoding="utf-8",
        )

        if output_dir.exists():
            raise FileExistsError(
                "Model output directory already exists"
            )

        staging_dir.rename(output_dir)

    return metadata


def load_model_bundle(
    model_dir: Path,
) -> ModelBundle:

    """Load artifacts from a trusted local directory only."""

    model_dir = Path(model_dir)

    metadata = json.loads(
        (model_dir / METADATA_FILENAME).read_text(
            encoding="utf-8"
        )
    )

    required_metadata = {
        "artifact_schema_version",
        "algorithm",
        "model_version",
        "feature_schema_version",
        "feature_names",
        "threshold",
        "seed",
        "n_estimators",
        "training_rows",
        "validation_rows",
        "test_rows",
        "test_metrics",
        "environment",
        "estimator_sha256",
    }

    if not isinstance(metadata, dict) or not (
        required_metadata <= metadata.keys()
    ):
        raise ValueError(
            "Incomplete model metadata"
        )

    if metadata["artifact_schema_version"] != (
        ARTIFACT_SCHEMA_VERSION
    ):
        raise ValueError(
            "Unsupported artifact schema version"
        )

    if metadata["algorithm"] != "IsolationForest":
        raise ValueError(
            "Unsupported model algorithm"
        )

    if metadata["model_version"] != MODEL_VERSION:
        raise ValueError(
            "Unsupported model version"
        )

    if metadata["feature_schema_version"] != (
        FEATURE_SCHEMA_VERSION
    ):
        raise ValueError(
            "Incompatible feature schema"
        )

    if metadata["feature_names"] != list(FEATURE_NAMES):
        raise ValueError(
            "Incompatible feature ordering"
        )

    if metadata["environment"] != runtime_versions():
        raise ValueError(
            "Incompatible model runtime environment"
        )

    threshold = metadata["threshold"]

    if (
        not isinstance(threshold, (int, float))
        or not 0 <= threshold <= 1
    ):
        raise ValueError(
            "Invalid model threshold"
        )

    for field in (
        "training_rows",
        "validation_rows",
        "test_rows",
        "n_estimators",
    ):
        if (
            not isinstance(metadata[field], int)
            or metadata[field] <= 0
        ):
            raise ValueError(
                f"Invalid metadata field: {field}"
            )

    if not isinstance(metadata["test_metrics"], dict):
        raise ValueError(
            "Invalid test metrics"
        )

    raw_model = (
        model_dir / MODEL_FILENAME
    ).read_bytes()

    if sha256_bytes(raw_model) != (
        metadata["estimator_sha256"]
    ):
        raise ValueError(
            "Model artifact checksum mismatch"
        )

    # Joblib deserialization is safe only for trusted
    # artifacts. A checksum alone is not authentication.
    estimator = joblib.load(
        io.BytesIO(raw_model)
    )

    if not isinstance(estimator, IsolationForest):
        raise ValueError(
            "Unexpected estimator type"
        )

    check_is_fitted(estimator)

    if estimator.n_features_in_ != len(FEATURE_NAMES):
        raise ValueError(
            "Incompatible estimator feature count"
        )

    if len(estimator.estimators_) != (
        metadata["n_estimators"]
    ):
        raise ValueError(
            "Estimator count mismatch"
        )

    if estimator.random_state != metadata["seed"]:
        raise ValueError(
            "Estimator seed mismatch"
        )

    return ModelBundle(
        model=IsolationForestModel(
            estimator=estimator,
            threshold=float(threshold),
        ),
        metadata=metadata,
    )
