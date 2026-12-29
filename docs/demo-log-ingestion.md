# Verified local demo log ingestion

This CLI connects the offline synthetic generator to the existing log ingestion
REST API without requiring new dependencies or changes to the backend.

## Start the local backend

Ensure PostgreSQL is healthy and the Java 21 application is running on
127.0.0.1:8080. Keep automatic rule and ML scheduling disabled during ingestion
so detectors do not evaluate a partially uploaded fixture.

## Generate and validate

From the repository root:

    python3 scripts/demo_log_generator.py --seed 42 > /tmp/aiops-live-demo.ndjson
    python3 scripts/demo_log_ingestion.py /tmp/aiops-live-demo.ndjson

The generator assigns a fresh run namespace when no run ID is supplied.
The second command is offline and validates the complete NDJSON input.
Every event must have the synthetic marker, supported fields, a valid
non-future UTC timestamp, and a generator-created demo service name.

## Submit

    python3 scripts/demo_log_ingestion.py /tmp/aiops-live-demo.ndjson --apply

The client checks backend health, refuses existing demo service namespaces,
posts each event once, validates the HTTP 201 response, and verifies exact
persisted counts by service and log level via the paginated log API.

Network access is opt-in, restricted to the local IPv4 loopback host,
and does not follow redirects or use a proxy. The default port is 8080;
a different local development port can be selected with --port.

The operation is not transactional across HTTP requests. If a request fails,
its server-side outcome may be unknown, so the tool stops and does not retry.
Never blindly resend the fixture. Inspect persisted data and use a fresh run
namespace for a new simulation. Do not use this tool against production.

## Tests

    python3 -m unittest discover -s scripts/tests -p 'test_demo_log_*.py' -v

Live log submission does not itself establish ML detection accuracy or create
a verified ML incident. The next stage exercises detector execution, persistent
evidence retrieval and the frontend investigation UI against real responses.
