from collections import Counter
from contextlib import redirect_stdout
from datetime import datetime, timedelta, timezone
import io
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

from scripts.demo_log_ingestion import (
    IngestionError, LocalBackend, ingest, main, read_dataset, validate_events,
)

PAYMENT = "demo-test-payment-service"
ORDER = "demo-test-order-service"
NOW = datetime.now(timezone.utc)


def event(service, level, offset):
    at = NOW - timedelta(minutes=10, seconds=offset)
    return {
        "serviceName": service, "level": level,
        "message": "[SYNTHETIC DEMO] test event",
        "timestamp": at.isoformat().replace("+00:00", "Z"),
    }


def fixture():
    return [event(PAYMENT, "ERROR", 2), event(PAYMENT, "WARN", 1), event(ORDER, "INFO", 0)]


class FakeBackend:
    def __init__(self, existing=None, fail_after=None, incorrect_count=False):
        self.base_counts = Counter(existing or {})
        self.submitted = []
        self.health_checks = 0
        self.fail_after = fail_after
        self.incorrect_count = incorrect_count

    def health(self):
        self.health_checks += 1

    def count(self, service, level=None):
        if level is None:
            total = self.base_counts[service] + sum(e["serviceName"] == service for e in self.submitted)
            return total + int(self.incorrect_count and bool(self.submitted))
        return sum(e["serviceName"] == service and e["level"] == level for e in self.submitted)

    def submit(self, event):
        if self.fail_after is not None and len(self.submitted) == self.fail_after:
            raise IngestionError("simulated connection failure")
        self.submitted.append(event)


class DemoLogIngestionTest(unittest.TestCase):
    def test_valid_fixture_contract(self):
        self.assertEqual(validate_events(fixture()), fixture())

    def test_rejects_non_demo_service(self):
        events = fixture()
        events[0]["serviceName"] = "production-payment"
        with self.assertRaisesRegex(IngestionError, "demo service"):
            validate_events(events)

    def test_rejects_non_synthetic_message(self):
        events = fixture()
        events[0]["message"] = "unmarked"
        with self.assertRaisesRegex(IngestionError, "synthetic message"):
            validate_events(events)

    def test_rejects_duplicate_and_future_timestamp(self):
        events = fixture()
        with self.assertRaisesRegex(IngestionError, "Duplicate"):
            validate_events(events + [events[0]])
        events[0]["timestamp"] = (NOW + timedelta(days=1)).isoformat().replace("+00:00", "Z")
        with self.assertRaisesRegex(IngestionError, "Future"):
            validate_events(events)

    def test_rejects_mixed_run_namespaces(self):
        events = fixture()
        events[-1]["serviceName"] = "demo-other-order-service"
        with self.assertRaisesRegex(IngestionError, "one run ID"):
            validate_events(events)

    def test_dry_run_never_constructs_http_client(self):
        with tempfile.TemporaryDirectory() as folder:
            file = Path(folder) / "demo.ndjson"
            file.write_text("\n".join(json.dumps(e) for e in fixture()) + "\n")
            with patch("scripts.demo_log_ingestion.LocalBackend") as client, redirect_stdout(io.StringIO()) as output:
                self.assertEqual(main([str(file)]), 0)
                client.assert_not_called()
                self.assertIn("Dry run", output.getvalue())

    def test_rejects_malformed_ndjson(self):
        with tempfile.TemporaryDirectory() as folder:
            file = Path(folder) / "demo.ndjson"
            file.write_text("{not json}\n")
            with self.assertRaisesRegex(IngestionError, "line 1"):
                read_dataset(file)

    def test_ingests_and_verifies_counts(self):
        client = FakeBackend()
        counts = ingest(fixture(), client)
        self.assertEqual(client.health_checks, 1)
        self.assertEqual(client.submitted, fixture())
        self.assertEqual(counts[PAYMENT], {"ERROR": 1, "WARN": 1})
        self.assertEqual(counts[ORDER], {"INFO": 1})

    def test_existing_logs_refuse_submission(self):
        client = FakeBackend(existing={ORDER: 1})
        with self.assertRaisesRegex(IngestionError, "Existing logs"):
            ingest(fixture(), client)
        self.assertEqual(client.submitted, [])

    def test_partial_failure_does_not_retry(self):
        client = FakeBackend(fail_after=1)
        with self.assertRaisesRegex(IngestionError, "1/3 confirmed submissions"):
            ingest(fixture(), client)
        self.assertEqual(len(client.submitted), 1)

    def test_persistence_mismatch_fails_without_resubmission(self):
        client = FakeBackend(incorrect_count=True)
        with self.assertRaisesRegex(IngestionError, "persistence verification failed"):
            ingest(fixture(), client)
        self.assertEqual(len(client.submitted), 3)

    def test_http_client_validates_log_response(self):
        client = LocalBackend()
        payload = fixture()[0]
        with patch.object(client, "request", return_value={
            **payload, "id": "123e4567-e89b-12d3-a456-426614174001",
        }) as request:
            client.submit(payload)
            request.assert_called_once_with("/api/v1/logs", payload=payload, expected_status=201)
        with patch.object(client, "request", return_value={**payload, "id": "bad"}):
            with self.assertRaisesRegex(IngestionError, "valid ID"):
                client.submit(payload)

    def test_count_rejects_invalid_metadata(self):
        client = LocalBackend()
        with patch.object(client, "request", return_value={"totalElements": True}):
            with self.assertRaisesRegex(IngestionError, "invalid log count"):
                client.count(PAYMENT)


if __name__ == "__main__":
    unittest.main()
