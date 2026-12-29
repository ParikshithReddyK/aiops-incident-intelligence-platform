# Local hybrid ML demonstration replay

Run the synthetic log generator and verified ingestion CLI first, with both
automatic schedulers disabled. Keep the ordinary backend on port 8080 and
the trusted Python intelligence service (including its published model) on
port 8000 running. The demonstration does not depend on finishing ingestion
before a wall-clock scheduler boundary.

From the repository root, derive the target from the already-ingested fixture:

    DEMO_SERVICE=$(python3 scripts/verify_demo_ml.py /tmp/aiops-live-demo.ndjson --service)
    DEMO_END=$(python3 scripts/verify_demo_ml.py /tmp/aiops-live-demo.ndjson --window-end)

Start a separate non-web Spring Boot process with the local PostgreSQL
configuration (source the existing local .env file first):

    cd backend
    ./gradlew bootRun --args="--spring.profiles.active=demo-replay --spring.main.web-application-type=none --aiops.detection.scheduling-enabled=false --aiops.ml.analysis.scheduling-enabled=false --aiops.ml.analysis.window-minutes=5 --aiops.ml.analysis.baseline-windows=5 --aiops.ml.hybrid.mode=HYBRID --aiops.demo.service=$DEMO_SERVICE --aiops.demo.window-end=$DEMO_END"

The opt-in runner rejects non-demo service names, uncompleted or unaligned
windows, non-local databases, web mode, enabled schedulers, and incorrect
detector mode. It analyzes only the selected service using the existing
collector and detection services, then persists only a real hybrid anomaly
with successful statistical and model assessments. It does not override
the trained model's classification. The normal app has no added endpoint.
The same completed window can be replayed: the existing transactional
duplicate protection should return DUPLICATE without overwriting evidence.

After replay, with the ordinary backend still running:

    cd ..
    python3 scripts/verify_demo_ml.py /tmp/aiops-live-demo.ndjson

This verifies the exact incident window and feature counts, one persisted
incident, hybrid trigger and detector evidence, the model classification,
legacy statistical evidence when applicable, and RCA signal collection.
It prints links to the frontend. Run it again after a duplicate replay
to verify that exactly one incident remains.

Run automated tests:

    python3 -m unittest discover -s scripts/tests -p 'test_demo_*.py' -v
    cd backend
    ./gradlew test --tests '*DemoMlReplayRunnerTest'

This is a local demonstration replay, not a production operator API.
Synthetic observations and scores do not establish real-world prediction
accuracy or prove a root cause. Stop the non-web replay process if it
remains running after the result is logged.
