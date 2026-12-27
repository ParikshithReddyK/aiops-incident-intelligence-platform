# Explainable incident investigation

The React application exposes persisted anomaly evidence and read-only,
on-demand root cause analysis for a selected incident.

## Routes

- `/anomalies`: select a persisted incident from the paginated incident API.
- `/anomalies?incidentId=<uuid>`: view its existing anomaly evidence.
- `/root-cause`: select an incident for heuristic RCA.
- `/root-cause?incidentId=<uuid>`: view the selected incident's RCA result.
- `/incidents/<uuid>`: links directly to both investigation views.

## API behavior

The anomaly view first requests
`GET /api/v1/incidents/{incidentId}/hybrid-evidence`.
Only a 404 triggers fallback to `GET /api/v1/incidents/{incidentId}/anomaly-evidence`.
An absent record is not treated as a normal prediction. Network errors,
unexpected HTTP statuses, and invalid response contracts remain errors.

Hybrid evidence displays observed features, detector outcomes, policy mode,
trigger, historical statistical assessments, and model prediction (when present).
Shadow mode is observational. Scores and thresholds are taken from the
stored model prediction; the frontend never generates a classification.
The Isolation Forest anomaly score is not a probability.

RCA uses `GET /api/v1/incidents/{incidentId}/root-cause-analysis`.
It displays evidence collection metadata, ranked candidates, their supporting
signals, and backend-provided investigation steps. A limit-exceeded response
does not display a partial ranking. Insufficient evidence does not imply
a confirmed absence of problems. Heuristic scores are not probabilities or
confirmed causal explanations. Nearby incidents are correlation context only.

Both pages resolve the incident and check that evidence matches its service and
event window. Queries have incident-scoped keys and support manual refresh.
No frontend action creates evidence or changes incident state.

## Verify

From the frontend module:

    npm run typecheck && npm test && npm run build

The contract and rendered-page tests use synthetic fixtures. Live inspection
requires the backend and frontend to be running and the selected incident to
exist in the local database. A rule-based incident without anomaly evidence
is a valid example of the missing-evidence state. To see populated model
evidence, use a genuinely persisted ML-generated incident rather than inventing
a score or copying a fixture into a live record.

Model validation and live hybrid integration are documented in the ML
training, inference, and live pipeline verification guides. Synthetic
held-out evaluation metrics do not establish production accuracy.
