"""Generate reproducible, synthetic log ingestion payloads as NDJSON.

This tool is offline: it never contacts the application or writes to its database.
"""
from __future__ import annotations

import argparse
from datetime import datetime, timedelta, timezone
import json
import random
import re
import sys
from uuid import uuid4

WINDOW_MINUTES = 5
WINDOW = timedelta(minutes=WINDOW_MINUTES)
RUN_ID_PATTERN = re.compile(r"[a-z0-9][a-z0-9-]{0,31}")

NORMAL_MESSAGES = {
    "INFO": (
        "Request completed successfully requestId={request_id}",
        "Health check passed requestId={request_id}",
        "Transaction committed requestId={request_id}",
    ),
    "WARN": (
        "Slow request observed requestId={request_id}",
        "Connection pool utilization elevated requestId={request_id}",
    ),
    "ERROR": (
        "Transient application failure requestId={request_id}",
    ),
}
INCIDENT_MESSAGES = {
    "INFO": NORMAL_MESSAGES["INFO"],
    "WARN": (
        "Database connection pool retry requested requestId={request_id}",
        "Database connection acquisition delayed requestId={request_id}",
    ),
    "ERROR": (
        "Database connection refused requestId={request_id}",
        "Database connection failed requestId={request_id}",
        "Unable to establish database connection requestId={request_id}",
    ),
}


def completed_boundary(now: datetime) -> datetime:
    """Return the UTC end of the most recent completed five-minute window."""
    if now.tzinfo is None or now.utcoffset() is None:
        raise ValueError("A timezone-aware datetime is required")
    now = now.astimezone(timezone.utc)
    return now.replace(
        minute=now.minute - now.minute % WINDOW_MINUTES,
        second=0,
        microsecond=0,
    )


def parse_boundary(value: str) -> datetime:
    try:
        date = datetime.fromisoformat(value.replace("Z", "+00:00"))
        if date.tzinfo is None or date.utcoffset() is None:
            raise ValueError("Missing timezone")
        date = date.astimezone(timezone.utc)
        if date != completed_boundary(date):
            raise ValueError("Not aligned")
        return date
    except ValueError as exc:
        raise argparse.ArgumentTypeError(
            "Use a timezone-aware five-minute boundary, e.g. 2026-12-28T12:00:00Z"
        ) from exc


def iso_utc(value: datetime) -> str:
    return value.astimezone(timezone.utc).isoformat().replace("+00:00", "Z")


def window_logs(
    rng: random.Random,
    service_name: str,
    start: datetime,
    *,
    incident: bool,
    sequence: int,
) -> list[dict[str, str]]:
    if incident:
        levels = ["ERROR"] * 65 + ["WARN"] * 10 + ["INFO"] * 5
        messages = INCIDENT_MESSAGES
    else:
        errors = rng.choices([0, 1], weights=[4, 1], k=1)[0]
        warnings = rng.randint(1, 3)
        total = rng.randint(18, 24)
        levels = ["ERROR"] * errors + ["WARN"] * warnings
        levels += ["INFO"] * (total - len(levels))
        messages = NORMAL_MESSAGES

    rng.shuffle(levels)
    seconds = sorted(rng.sample(range(int(WINDOW.total_seconds())), len(levels)))
    return [
        {
            "serviceName": service_name,
            "level": level,
            "message": "[SYNTHETIC DEMO] " + rng.choice(messages[level]).format(
                request_id=f"{sequence + index:08d}",
            ),
            "timestamp": iso_utc(start + timedelta(seconds=offset)),
        }
        for index, (offset, level) in enumerate(zip(seconds, levels))
    ]


def generate_logs(
    *, seed: int, run_id: str, end: datetime, baseline_windows: int = 12
) -> list[dict[str, str]]:
    """Return time-ordered API payloads, with a healthy control service.

    The final window is [end - five minutes, end). All prior windows
    are synthetic healthy baselines for both services.
    """
    if not RUN_ID_PATTERN.fullmatch(run_id):
        raise ValueError("run_id must contain 1-32 lowercase letters, digits or hyphens")
    if not 1 <= baseline_windows <= 288:
        raise ValueError("baseline_windows must be between 1 and 288")
    if end.tzinfo is None or end.utcoffset() is None:
        raise ValueError("end must be timezone-aware")
    end = end.astimezone(timezone.utc)
    if end != completed_boundary(end):
        raise ValueError("end must align to a five-minute boundary")

    rng = random.Random(seed)
    events: list[dict[str, str]] = []
    start = end - WINDOW * (baseline_windows + 1)
    services = (f"demo-{run_id}-payment-service", f"demo-{run_id}-order-service")

    for index in range(baseline_windows + 1):
        for service_index, service in enumerate(services):
            events.extend(window_logs(
                rng,
                service,
                start + WINDOW * index,
                incident=index == baseline_windows and service_index == 0,
                sequence=len(events),
            ))

    return sorted(events, key=lambda event: (event["timestamp"], event["serviceName"]))


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--run-id", default=None, help="Unique demo service namespace")
    parser.add_argument("--end", type=parse_boundary, help="UTC five-minute end boundary")
    parser.add_argument("--baseline-windows", type=int, default=12)
    args = parser.parse_args(argv)

    try:
        events = generate_logs(
            seed=args.seed,
            run_id=args.run_id if args.run_id is not None else uuid4().hex[:12],
            end=args.end if args.end is not None else completed_boundary(datetime.now(timezone.utc)),
            baseline_windows=args.baseline_windows,
        )
    except ValueError as exc:
        parser.error(str(exc))

    for event in events:
        print(json.dumps(event, separators=(",", ":"), ensure_ascii=False))
    print(f"Generated {len(events)} synthetic events (offline).", file=sys.stderr)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
