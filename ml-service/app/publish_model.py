"""Train, evaluate and publish an Isolation Forest model."""

import argparse
import json

from pathlib import Path

from app.isolation_forest import (
    DEFAULT_ESTIMATORS,
    DEFAULT_SEED,
)

from app.model_artifacts import (
    save_model_bundle,
    sha256_bytes,
)

from app.model_evaluation import evaluate_model

from app.train_model import (
    load_dataset_split,
    train_from_dataset,
)


def publish_model(
    data_dir: Path,
    output_dir: Path,
    *,
    seed: int = DEFAULT_SEED,
    n_estimators: int = DEFAULT_ESTIMATORS,
) -> dict:

    if output_dir.exists():
        raise FileExistsError(
            f"Model directory already exists: {output_dir}"
        )

    manifest_path = data_dir / "manifest.json"

    manifest_checksum = sha256_bytes(
        manifest_path.read_bytes()
    )

    result = train_from_dataset(
        data_dir,
        seed=seed,
        n_estimators=n_estimators,
    )

    # Access the held-out test dataset only after
    # model fitting and threshold calibration.
    test_split = load_dataset_split(
        data_dir,
        "test",
    )

    test_metrics = evaluate_model(
        model=result.model,
        features=test_split.features,
        labels=test_split.labels,
    )

    if sha256_bytes(
        manifest_path.read_bytes()
    ) != manifest_checksum:
        raise ValueError(
            "Dataset manifest changed during evaluation"
        )

    return save_model_bundle(
        output_dir=output_dir,
        result=result,
        test_metrics=test_metrics,
        dataset_manifest_sha256=manifest_checksum,
    )


def main() -> None:

    parser = argparse.ArgumentParser(
        description=(
            "Train, evaluate and publish an ML model"
        )
    )

    parser.add_argument(
        "--data-dir",
        type=Path,
        default=Path("data/generated"),
    )

    parser.add_argument(
        "--output-dir",
        type=Path,
        default=Path("models/isolation_forest"),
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

    try:
        metadata = publish_model(
            data_dir=args.data_dir,
            output_dir=args.output_dir,
            seed=args.seed,
            n_estimators=args.trees,
        )

    except FileExistsError as exc:
        parser.error(str(exc))

    print(
        json.dumps(
            metadata,
            indent=2,
        )
    )

    print(
        f"\nModel published to: "
        f"{args.output_dir.resolve()}"
    )


if __name__ == "__main__":
    main()
