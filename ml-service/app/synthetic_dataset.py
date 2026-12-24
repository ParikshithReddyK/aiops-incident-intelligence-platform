"""Generate reproducible synthetic anomaly detection datasets."""

import argparse
import csv
import hashlib
import json

from collections import Counter
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone
from pathlib import Path

import numpy as np

from app.ml_features import (
    FEATURE_NAMES,
    FEATURE_SCHEMA_VERSION,
    WINDOW_DURATION_SECONDS,
    feature_values,
)
from app.schemas import FeatureVector, LogLevel


DATASET_VERSION = "1.0"

DEFAULT_SEED = 42

START_TIME = datetime(
    2026, 1, 1, tzinfo=timezone.utc
)

ANOMALY_SCENARIOS = (
    "error_spike",
    "warning_spike",
    "volume_spike",
    "template_burst",
)

CSV_FIELDS = (
    "service_name",
    "window_start",
    "window_end",
    "label",
    "scenario",
    *FEATURE_NAMES,
)

SPLIT_COUNTS = {
    "train": (2000, 0),
    "validation": (240, 60),
    "test": (320, 80),
}


@dataclass(frozen=True)
class ServiceProfile:
    name: str
    mean_volume: float
    volume_deviation: float
    error_probability: float
    warning_probability: float
    template_ratio: float


SERVICE_PROFILES = (
    ServiceProfile(
        "payment-service",
        120, 18, 0.012, 0.045, 0.08,
    ),
    ServiceProfile(
        "order-service",
        180, 25, 0.008, 0.035, 0.10,
    ),
    ServiceProfile(
        "inventory-service",
        80, 12, 0.015, 0.060, 0.12,
    ),
    ServiceProfile(
        "authentication-service",
        150, 20, 0.010, 0.040, 0.07,
    ),
)


@dataclass(frozen=True)
class DatasetRow:
    vector: FeatureVector
    label: int
    scenario: str

    def to_csv_row(self) -> dict:
        return {
            "service_name": self.vector.service_name,
            "window_start": (
                self.vector.window_start.isoformat()
            ),
            "window_end": (
                self.vector.window_end.isoformat()
            ),
            "label": self.label,
            "scenario": self.scenario,
            **dict(
                zip(
                    FEATURE_NAMES,
                    feature_values(self.vector),
                    strict=True,
                )
            ),
        }


def _generate_vector(
    rng: np.random.Generator,
    profile: ServiceProfile,
    window_start: datetime,
    scenario: str,
) -> FeatureVector:

    volume = rng.normal(
        profile.mean_volume,
        profile.volume_deviation,
    )

    error_probability = float(
        np.clip(
            rng.normal(
                profile.error_probability,
                0.003,
            ),
            0.001,
            0.05,
        )
    )

    warning_probability = float(
        np.clip(
            rng.normal(
                profile.warning_probability,
                0.009,
            ),
            0.005,
            0.15,
        )
    )

    template_ratio = float(
        np.clip(
            rng.normal(
                profile.template_ratio,
                0.02,
            ),
            0.02,
            0.25,
        )
    )

    if scenario == "error_spike":
        error_probability = float(
            rng.uniform(0.25, 0.60)
        )

    elif scenario == "warning_spike":
        warning_probability = float(
            rng.uniform(0.30, 0.65)
        )

    elif scenario == "volume_spike":
        volume *= rng.uniform(3.5, 5.0)

    elif scenario == "template_burst":
        template_ratio = float(
            rng.uniform(0.55, 0.90)
        )

    elif scenario != "normal":
        raise ValueError(
            f"Unsupported scenario: {scenario}"
        )

    total = min(
        5000,
        max(20, round(float(volume))),
    )

    errors = int(
        rng.binomial(total, error_probability)
    )

    warnings = int(
        rng.binomial(
            total - errors,
            warning_probability,
        )
    )

    remaining = total - errors - warnings

    debug_count = int(
        rng.binomial(remaining, 0.05)
    )

    trace_count = int(
        rng.binomial(
            remaining - debug_count,
            0.01,
        )
    )

    info_count = (
        remaining - debug_count - trace_count
    )

    unique_templates = min(
        total,
        max(1, round(total * template_ratio)),
    )

    window_end = window_start + timedelta(
        seconds=WINDOW_DURATION_SECONDS
    )

    severity_counts = {
        level: 0 for level in LogLevel
    }

    severity_counts.update({
        LogLevel.ERROR: errors,
        LogLevel.WARN: warnings,
        LogLevel.INFO: info_count,
        LogLevel.DEBUG: debug_count,
        LogLevel.TRACE: trace_count,
    })

    return FeatureVector(
        service_name=profile.name,
        window_start=window_start,
        window_end=window_end,
        duration_seconds=WINDOW_DURATION_SECONDS,
        total_logs=total,
        error_count=errors,
        warning_count=warnings,
        error_rate=errors / total,
        warning_rate=warnings / total,
        logs_per_minute=total / 5,
        unique_message_templates=unique_templates,
        severity_counts=severity_counts,
    )


def _generate_split(
    rng: np.random.Generator,
    normal_count: int,
    anomaly_count: int,
    start_time: datetime,
) -> list[DatasetRow]:

    scenarios = ["normal"] * normal_count

    scenarios.extend(
        ANOMALY_SCENARIOS[
            index % len(ANOMALY_SCENARIOS)
        ]
        for index in range(anomaly_count)
    )

    rng.shuffle(scenarios)

    rows = []

    for index, scenario in enumerate(scenarios):

        profile = SERVICE_PROFILES[
            int(rng.integers(len(SERVICE_PROFILES)))
        ]

        window_start = start_time + timedelta(
            seconds=index * WINDOW_DURATION_SECONDS
        )

        vector = _generate_vector(
            rng=rng,
            profile=profile,
            window_start=window_start,
            scenario=scenario,
        )

        # Ensure every sample satisfies the ML contract.
        feature_values(vector)

        rows.append(
            DatasetRow(
                vector=vector,
                label=int(scenario != "normal"),
                scenario=scenario,
            )
        )

    return rows


def generate_dataset(
    seed: int = DEFAULT_SEED,
) -> dict[str, list[DatasetRow]]:

    if seed < 0:
        raise ValueError(
            "Seed must not be negative"
        )

    random_streams = np.random.SeedSequence(
        seed
    ).spawn(len(SPLIT_COUNTS))

    dataset = {}
    current_start = START_TIME

    for (
        (split_name, counts),
        random_stream,
    ) in zip(
        SPLIT_COUNTS.items(),
        random_streams,
        strict=True,
    ):

        normal_count, anomaly_count = counts

        rng = np.random.default_rng(random_stream)

        rows = _generate_split(
            rng=rng,
            normal_count=normal_count,
            anomaly_count=anomaly_count,
            start_time=current_start,
        )

        dataset[split_name] = rows

        # The next split starts after the previous split.
        current_start = rows[-1].vector.window_end

    return dataset


def _sha256(path: Path) -> str:
    return hashlib.sha256(
        path.read_bytes()
    ).hexdigest()


def write_dataset(
    output_dir: Path,
    seed: int = DEFAULT_SEED,
) -> dict:

    dataset = generate_dataset(seed)

    output_dir.mkdir(
        parents=True,
        exist_ok=True,
    )

    manifest = {
        "dataset_version": DATASET_VERSION,
        "feature_schema_version": FEATURE_SCHEMA_VERSION,
        "feature_names": list(FEATURE_NAMES),
        "seed": seed,
        "numpy_version": np.__version__,
        "window_duration_seconds": (
            WINDOW_DURATION_SECONDS
        ),
        "synthetic": True,
        "splits": {},
    }

    for split_name, rows in dataset.items():

        filename = f"{split_name}.csv"
        path = output_dir / filename

        with path.open(
            "w",
            encoding="utf-8",
            newline="",
        ) as handle:

            writer = csv.DictWriter(
                handle,
                fieldnames=CSV_FIELDS,
                lineterminator="\n",
            )

            writer.writeheader()

            for row in rows:
                writer.writerow(row.to_csv_row())

        labels = Counter(
            row.label for row in rows
        )

        scenarios = Counter(
            row.scenario for row in rows
        )

        manifest["splits"][split_name] = {
            "file": filename,
            "rows": len(rows),
            "normal": labels[0],
            "anomalous": labels[1],
            "scenarios": dict(scenarios),
            "sha256": _sha256(path),
        }

    manifest_path = output_dir / "manifest.json"

    manifest_path.write_text(
        json.dumps(
            manifest,
            indent=2,
            sort_keys=True,
        ) + "\n",
        encoding="utf-8",
    )

    return manifest


def main() -> None:

    parser = argparse.ArgumentParser(
        description=(
            "Generate synthetic ML anomaly datasets"
        )
    )

    parser.add_argument(
        "--output-dir",
        type=Path,
        default=Path("data/generated"),
    )

    parser.add_argument(
        "--seed",
        type=int,
        default=DEFAULT_SEED,
    )

    args = parser.parse_args()

    if args.seed < 0:
        parser.error(
            "--seed must not be negative"
        )

    manifest = write_dataset(
        output_dir=args.output_dir,
        seed=args.seed,
    )

    print("\nSynthetic dataset generated")
    print(f"Seed: {manifest['seed']}")
    print(f"Output: {args.output_dir.resolve()}\n")

    for split_name, details in (
        manifest["splits"].items()
    ):
        print(
            f"{split_name}: "
            f"{details['rows']} rows | "
            f"{details['normal']} normal | "
            f"{details['anomalous']} anomalous"
        )

    print("\nDataset manifest saved successfully.")


if __name__ == "__main__":
    main()
