"""Validate generated demo NDJSON and optionally ingest into the local backend.

No network requests occur without --apply. Submission is deliberately not retried.
"""
from __future__ import annotations

import argparse
from collections import Counter
from datetime import datetime, timezone
import json
from pathlib import Path
import re
import sys
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import (
    HTTPRedirectHandler, ProxyHandler, Request, build_opener,
)
from uuid import UUID

SERVICE = re.compile(r"demo-([a-z0-9][a-z0-9-]{0,31})-(payment|order)-service")
LEVELS = ("INFO", "WARN", "ERROR")
FIELDS = {"serviceName", "level", "message", "timestamp"}
MAX_EVENTS = 20_000
MAX_LINE_BYTES = 4096
MAX_RESPONSE_BYTES = 1024 * 1024


class IngestionError(RuntimeError):
    """An invalid fixture or an unexpected ingestion outcome."""


def parse_timestamp(value: object) -> datetime:
    if not isinstance(value, str) or not value.endswith("Z"):
        raise IngestionError("Expected a UTC timestamp ending in Z")
    try:
        return datetime.fromisoformat(value[:-1] + "+00:00")
    except ValueError as exc:
        raise IngestionError("Invalid timestamp") from exc


def validate_events(events: list[object], *, now: datetime | None = None) -> list[dict[str, str]]:
    if not events or len(events) > MAX_EVENTS:
        raise IngestionError(f"Expected between 1 and {MAX_EVENTS} events")
    now = now or datetime.now(timezone.utc)
    run_ids: set[str] = set()
    service_kinds: set[str] = set()
    seen: set[tuple[str, datetime]] = set()
    validated: list[dict[str, str]] = []

    for index, event in enumerate(events, start=1):
        try:
            if not isinstance(event, dict) or set(event) != FIELDS:
                raise IngestionError("Unexpected log fields")
            if not all(isinstance(value, str) for value in event.values()):
                raise IngestionError("Log fields must be strings")
            match = SERVICE.fullmatch(event["serviceName"])
            if not match:
                raise IngestionError("Only generator-created demo service names are accepted")
            if event["level"] not in LEVELS:
                raise IngestionError("Unsupported demo log level")
            if not event["message"].startswith("[SYNTHETIC DEMO] "):
                raise IngestionError("Missing synthetic message marker")
            timestamp = parse_timestamp(event["timestamp"])
            if timestamp > now:
                raise IngestionError("Future timestamps are not accepted")
            key = (event["serviceName"], timestamp)
            if key in seen:
                raise IngestionError("Duplicate service/timestamp combination")
            seen.add(key)
            run_ids.add(match.group(1))
            service_kinds.add(match.group(2))
            validated.append(event)
        except IngestionError as exc:
            raise IngestionError(f"Event {index}: {exc}") from exc

    if len(run_ids) != 1 or service_kinds != {"payment", "order"}:
        raise IngestionError("A fixture must contain one run ID with both demo services")
    return validated


def read_dataset(path: Path) -> list[dict[str, str]]:
    events: list[object] = []
    with path.open("rb") as source:
        while line := source.readline(MAX_LINE_BYTES + 1):
            if len(line) > MAX_LINE_BYTES:
                raise IngestionError(f"NDJSON line {len(events) + 1} is too large")
            if len(events) >= MAX_EVENTS:
                raise IngestionError(f"Dataset exceeds {MAX_EVENTS} events")
            try:
                events.append(json.loads(line))
            except (ValueError, UnicodeError) as exc:
                raise IngestionError(f"Invalid JSON on line {len(events) + 1}") from exc
    return validate_events(events)


def expected_counts(events: list[dict[str, str]]) -> dict[str, Counter]:
    counts: dict[str, Counter] = {}
    for event in events:
        counts.setdefault(event["serviceName"], Counter())[event["level"]] += 1
    return counts


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


class LocalBackend:
    """HTTP client restricted to IPv4 loopback, without proxying or redirects."""

    def __init__(self, port: int = 8080, timeout: float = 10):
        if not 1 <= port <= 65535:
            raise ValueError("Port must be between 1 and 65535")
        self.base = f"http://127.0.0.1:{port}"
        self.timeout = timeout
        self.opener = build_opener(ProxyHandler({}), NoRedirect())

    def request(self, path: str, *, payload=None, expected_status=200):
        data = None if payload is None else json.dumps(payload).encode("utf-8")
        headers = {"Accept": "application/json"}
        if data is not None:
            headers["Content-Type"] = "application/json"
        method = "POST" if data is not None else "GET"
        request = Request(self.base + path, data=data, headers=headers, method=method)
        try:
            with self.opener.open(request, timeout=self.timeout) as response:
                if response.status != expected_status:
                    raise IngestionError(f"{method} {path}: expected HTTP {expected_status}, got {response.status}")
                body = response.read(MAX_RESPONSE_BYTES + 1)
                if len(body) > MAX_RESPONSE_BYTES:
                    raise IngestionError("Backend response exceeds the size limit")
                try:
                    return json.loads(body)
                except (ValueError, UnicodeError) as exc:
                    raise IngestionError("Backend returned invalid JSON") from exc
        except HTTPError as exc:
            raise IngestionError(f"{method} {path}: HTTP {exc.code}") from exc
        except (URLError, OSError) as exc:
            raise IngestionError(f"{method} {path}: local backend connection failed") from exc

    def health(self) -> None:
        response = self.request("/actuator/health")
        if not isinstance(response, dict) or response.get("status") != "UP":
            raise IngestionError("Backend health is not UP")

    def count(self, service: str, level: str | None = None) -> int:
        params = {"serviceName": service, "page": "0", "size": "1"}
        if level is not None:
            params["level"] = level
        response = self.request("/api/v1/logs/page?" + urlencode(params))
        total = response.get("totalElements") if isinstance(response, dict) else None
        if type(total) is not int or total < 0:
            raise IngestionError("Backend returned an invalid log count")
        return total

    def submit(self, event: dict[str, str]) -> None:
        response = self.request("/api/v1/logs", payload=event, expected_status=201)
        if not isinstance(response, dict):
            raise IngestionError("Invalid ingestion response")
        try:
            UUID(response["id"])
        except (KeyError, ValueError, TypeError, AttributeError) as exc:
            raise IngestionError("Ingestion response has no valid ID") from exc
        for field in ("serviceName", "level", "message"):
            if response.get(field) != event[field]:
                raise IngestionError(f"Ingestion response {field} mismatch")
        if parse_timestamp(response.get("timestamp")) != parse_timestamp(event["timestamp"]):
            raise IngestionError("Ingestion response timestamp mismatch")


def ingest(events: list[dict[str, str]], backend: LocalBackend) -> dict[str, Counter]:
    # Validate the entire fixture before making any network request.
    events = validate_events(events)
    counts = expected_counts(events)
    backend.health()
    for service in counts:
        if backend.count(service) != 0:
            raise IngestionError(f"Existing logs found for {service}; use a fresh run ID")

    confirmed = 0
    try:
        for event in events:
            backend.submit(event)
            confirmed += 1
    except IngestionError as exc:
        raise IngestionError(
            f"Stopped after {confirmed}/{len(events)} confirmed submissions. "
            f"The last request may have committed. Do not resend this fixture: {exc}"
        ) from exc

    try:
        for service, levels in counts.items():
            if backend.count(service) != sum(levels.values()):
                raise IngestionError(f"Total count mismatch for {service}")
            for level in LEVELS:
                if backend.count(service, level) != levels[level]:
                    raise IngestionError(f"{level} count mismatch for {service}")
    except IngestionError as exc:
        raise IngestionError(
            f"All {confirmed} submissions were confirmed, but persistence verification "
            f"failed. Do not resend this fixture: {exc}"
        ) from exc
    return counts


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("dataset", type=Path, help="Generated NDJSON fixture")
    parser.add_argument("--apply", action="store_true", help="Actually submit to local backend")
    parser.add_argument("--port", type=int, default=8080)
    args = parser.parse_args(argv)

    try:
        events = read_dataset(args.dataset)
        counts = expected_counts(events)
        print(f"Validated {len(events)} synthetic events", flush=True)
        for service, levels in sorted(counts.items()):
            print(f"  {service}: {dict(sorted(levels.items()))}", flush=True)
        if not args.apply:
            print("Dry run: no network requests were made.")
            return 0
        ingest(events, LocalBackend(port=args.port))
        print(f"SUCCESS: {len(events)} events submitted and verified by service and level.")
        return 0
    except (IngestionError, OSError, ValueError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
