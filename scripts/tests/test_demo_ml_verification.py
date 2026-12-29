from copy import deepcopy
from datetime import datetime, timedelta, timezone
import unittest

from scripts.demo_log_ingestion import IngestionError
from scripts.verify_demo_ml import target, verify

SERVICE = "demo-test-payment-service"
END = datetime(2026, 12, 1, 12, 0, tzinfo=timezone.utc)
START = END - timedelta(minutes=5)
ID = "123e4567-e89b-12d3-a456-426614174001"
WINDOW = {
    "serviceName": SERVICE,
    "windowStart": START.isoformat().replace("+00:00", "Z"),
    "windowEnd": END.isoformat().replace("+00:00", "Z"),
}
EXPECTED = {**WINDOW, "totalLogs": 80, "errorCount": 65, "warningCount": 10}
STAT = {**WINDOW, "isAnomaly": True, "current": EXPECTED}
PREDICTION = {**WINDOW, "algorithm": "IsolationForest", "modelVersion": "1.0",
              "isAnomaly": True, "anomalyScore": .72, "threshold": .55}
HYBRID = {"incidentId": ID, "evidence": {
    "mode": "HYBRID", "decision": "ANOMALY_DETECTED", "trigger": "BOTH",
    "current": EXPECTED, "statisticalAssessment": STAT, "statisticalStatus": "ANOMALOUS",
    "model": {"status": "ANOMALOUS", "prediction": PREDICTION},
}}
INCIDENT = {**WINDOW, "id": ID, "eventCount": 80}
RCA = {**WINDOW, "incidentId": ID, "collectedLogCount": 75, "logCollectionStatus": "COMPLETE",
       "analysis": {"status": "CANDIDATES_FOUND", "candidates": [
           {"category": "DATABASE_CONNECTIVITY", "score": 85},
       ]}}


class FakeBackend:
    def __init__(self):
        self.incidents = [deepcopy(INCIDENT)]
        self.hybrid = deepcopy(HYBRID)
        self.rca = deepcopy(RCA)

    def health(self): pass

    def request(self, path):
        if path.startswith("/api/v1/incidents?"):
            return {"content": self.incidents, "last": True}
        if path.endswith("/hybrid-evidence"):
            return self.hybrid
        if path.endswith("/anomaly-evidence"):
            return {"incidentId": ID, "assessment": deepcopy(STAT)}
        if path.endswith("/root-cause-analysis"):
            return self.rca
        raise AssertionError(path)


class DemoMlVerificationTest(unittest.TestCase):
    def test_target_uses_fixture_not_wall_clock(self):
        events = []
        for index, level in enumerate(["ERROR"]*65 + ["WARN"]*10 + ["INFO"]*5):
            events.append({"serviceName": SERVICE, "level": level,
                           "timestamp": (START + timedelta(seconds=index)).isoformat().replace("+00:00", "Z")})
        self.assertEqual(target(events), EXPECTED)

    def test_verifies_persisted_evidence_and_rca(self):
        result = verify(FakeBackend(), EXPECTED)
        self.assertEqual(result["incidentId"], ID)
        self.assertEqual(result["trigger"], "BOTH")
        self.assertEqual(result["anomalyScore"], .72)
        self.assertEqual(result["rootCauseCandidates"][0]["category"], "DATABASE_CONNECTIVITY")

    def test_duplicate_incidents_fail(self):
        backend = FakeBackend()
        backend.incidents.append(deepcopy(INCIDENT))
        with self.assertRaisesRegex(IngestionError, "exactly one incident"):
            verify(backend, EXPECTED)

    def test_incorrect_event_count_fails(self):
        backend = FakeBackend()
        backend.hybrid["evidence"]["current"]["totalLogs"] = 79
        with self.assertRaisesRegex(IngestionError, "totalLogs mismatch"):
            verify(backend, EXPECTED)

    def test_missing_model_prediction_fails(self):
        backend = FakeBackend()
        backend.hybrid["evidence"]["model"]["prediction"] = None
        with self.assertRaisesRegex(IngestionError, "model prediction"):
            verify(backend, EXPECTED)

    def test_inconsistent_trigger_fails(self):
        backend = FakeBackend()
        backend.hybrid["evidence"]["trigger"] = "MODEL"
        with self.assertRaisesRegex(IngestionError, "trigger mismatch"):
            verify(backend, EXPECTED)

    def test_rca_count_mismatch_fails(self):
        backend = FakeBackend()
        backend.rca["collectedLogCount"] = 74
        with self.assertRaisesRegex(IngestionError, "RCA signal count mismatch"):
            verify(backend, EXPECTED)
