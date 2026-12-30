"""Export model-library pins from the environment that runs the trained model.

Run with the ML service's virtualenv interpreter, not the system Python.
The version-only constraints are portable across macOS and Linux when wheels
are available. No local file URLs, credentials, or other packages are exported.
"""

from importlib.metadata import PackageNotFoundError, version
from pathlib import Path
import re
import sys


PACKAGES = ("numpy", "scipy", "scikit-learn", "joblib", "threadpoolctl")
ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "ml-service" / "model-runtime-constraints.txt"


def main() -> int:
    if sys.version_info[:2] != (3, 14):
        print("Run with the Python 3.14 ML virtual environment.", file=sys.stderr)
        return 1

    pins = []
    for name in PACKAGES:
        try:
            installed = version(name)
        except PackageNotFoundError:
            print(f"Missing {name}; use the trained model's environment.", file=sys.stderr)
            return 1
        if not re.fullmatch(r"[0-9][A-Za-z0-9.\-+!]*", installed):
            print(f"Unsupported version for {name}: {installed}", file=sys.stderr)
            return 1
        pins.append(f"{name}=={installed}")

    OUTPUT.write_text(
        "# Generated from the local trained-model environment.\n"
        "# Re-export after retraining with a different dependency version.\n"
        + "\n".join(pins)
        + "\n",
        encoding="utf-8",
    )
    print(f"Wrote {OUTPUT.relative_to(ROOT)}")
    print("\n".join(pins))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
