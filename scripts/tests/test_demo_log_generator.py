from collections import Counter
from datetime import datetime, timedelta, timezone
import argparse
import contextlib
import io
import json
import unittest

from scripts.demo_log_generator import (
    WINDOW,
    completed_boundary,
    generate_logs,
    main,
    parse_boundary,
)

END = datetime(2026, 12, 28, 12, 0, tzinfo=timezone.utc)
RUN = "test"
PARAMS = dict(seed=42, run_id=RUN, end=END, baseline_windows=12)
PAYMENT = f"demo-{RUN}-payment-service"
ORDER = f"demo-{RUN}-order-service"


def timestamp(event):
    return datetime.fromisoformat(event["timestamp"].replace("Z", "+00:00"))


class DemoLogGeneratorTest(unittest.TestCase):
    def test_deterministic_given_fixed_inputs(self):
        self.assertEqual(generate_logs(**PARAMS), generate_logs(**PARAMS))
        self.assertNotEqual(generate_logs(**PARAMS), generate_logs(**{**PARAMS, "seed": 7}))

    def test_ingestion_contract_and_synthetic_labels(self):
        events = generate_logs(**PARAMS)
        for event in events:
            self.assertEqual(set(event), {"serviceName", "level", "message", "timestamp"})
            self.assertIn(event["serviceName"], {PAYMENT, ORDER})
            self.assertIn(event["level"], {"INFO", "WARN", "ERROR"})
            self.assertTrue(event["message"].startswith("[SYNTHETIC DEMO] "))
            self.assertTrue(event["timestamp"].endswith("Z"))
            self.assertLessEqual(len(event["serviceName"]), 100)

    def test_half_open_windows_and_chronological_order(self):
        dates = [timestamp(event) for event in generate_logs(**PARAMS)]
        self.assertEqual(dates, sorted(dates))
        self.assertTrue(all(END - WINDOW * 13 <= date < END for date in dates))

    def test_baseline_and_control_remain_low_error(self):
        events = generate_logs(**PARAMS)
        for index in range(13):
            start = END - WINDOW * (13 - index)
            for service in [PAYMENT, ORDER]:
                if index == 12 and service == PAYMENT:
                    continue
                data = [e for e in events if e["serviceName"] == service
                        and start <= timestamp(e) < start + WINDOW]
                self.assertTrue(18 <= len(data) <= 24)
                self.assertLessEqual(sum(e["level"] == "ERROR" for e in data), 1)

    def test_final_payment_window_has_controlled_error_burst(self):
        events = generate_logs(**PARAMS)
        levels = Counter(e["level"] for e in events
                         if e["serviceName"] == PAYMENT and timestamp(e) >= END - WINDOW)
        self.assertEqual(levels, {"ERROR": 65, "WARN": 10, "INFO": 5})

    def test_validation(self):
        self.assertEqual(completed_boundary(END + timedelta(minutes=4, seconds=59)), END)
        self.assertEqual(parse_boundary("2026-12-28T17:30:00+05:30"), END)
        with self.assertRaises(argparse.ArgumentTypeError):
            parse_boundary("2026-12-28T12:01:00Z")
        for overrides in [
            {"run_id": ""},
            {"run_id": "invalid service"},
            {"baseline_windows": 0},
            {"baseline_windows": 289},
            {"end": END.replace(tzinfo=None)},
        ]:
            with self.subTest(overrides=overrides), self.assertRaises(ValueError):
                generate_logs(**{**PARAMS, **overrides})

    def test_cli_emits_only_json_lines_to_stdout(self):
        output, diagnostics = io.StringIO(), io.StringIO()
        with contextlib.redirect_stdout(output), contextlib.redirect_stderr(diagnostics):
            result = main(["--seed", "42", "--run-id", RUN, "--end", "2026-12-28T12:00:00Z"])
        self.assertEqual(result, 0)
        self.assertEqual([json.loads(line) for line in output.getvalue().splitlines()],
                         generate_logs(**PARAMS))
        self.assertIn("synthetic events (offline)", diagnostics.getvalue())


if __name__ == "__main__":
    unittest.main()
