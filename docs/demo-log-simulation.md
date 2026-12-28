# Reproducible synthetic log simulation

Generate an isolated demonstration workload without needing a running backend,
database, ML service, or frontend. The generator uses only Python's standard
library and writes newline-delimited JSON (NDJSON) to standard output. It does
not perform HTTP requests or change the database.

## Scenario

- Two namespaced services: payment (incident target) and order (healthy control).
- Twelve five-minute baseline windows by default, with 18–24 logs per service
  per window, at most one error each, and ordinary warning traffic.
- In the final payment window, an explicitly synthetic database connectivity
  incident creates 65 errors, 10 warnings and 5 informational logs.
- The order service remains healthy in the final window.
- A fixed seed, run ID, end boundary and window count reproduce the workload.
- Every event has the existing ingestion API's serviceName, level, message and
  timestamp fields. All messages are explicitly synthetic; time ranges are
  half-open and timestamps are UTC.

## Generate a fixture

From the repository root:

    python3 scripts/demo_log_generator.py --seed 42 --run-id portfolio-demo \
      --end 2026-12-28T12:00:00Z > /tmp/aiops-demo-logs.ndjson

The example boundary is fixed to make the output reproducible. Omitting
`--end` selects the latest completed UTC five-minute boundary; omitting
`--run-id` creates a unique service namespace. The number of baseline windows
can be configured from 1 to 288. Generate files outside the Git repository.

Run the offline tests:

    python3 -m unittest discover -s scripts/tests -p 'test_demo_log_generator.py' -v

The payment burst exceeds the initial rule threshold of 50 errors. This is
a controlled synthetic scenario, not proof of production model performance.
The generator does not yet submit events, create incidents, or verify ML
predictions. Live ingestion and evidence verification are separate steps.
