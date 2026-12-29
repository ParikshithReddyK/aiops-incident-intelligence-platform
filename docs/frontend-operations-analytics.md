# Live operations analytics

The overview visualizes the actual persisted logs and incidents, using the
same typed REST clients as the log explorer and incident management screens.
It requires no new runtime dependencies or backend endpoints.

## Chart definitions

| Chart | Data | Scope |
| --- | --- | --- |
| Log activity | Counts per event timestamp | Six contiguous one-hour or four-hour buckets |
| Log severity distribution | TRACE, DEBUG, INFO, WARN, ERROR counts | The selected six-hour or 24-hour range |
| Incident status breakdown | OPEN, ACKNOWLEDGED, RESOLVED counts | All persisted incidents |

Log activity and severity use UTC ranges with an inclusive start and exclusive
end. The initial end is rounded down to a completed minute; the unfinished
minute is excluded. The default is six hours. The time-range selector and
Refresh charts button recalculate the current anchor. The incident status
chart deliberately does not change scope with the log range.

Every count request uses page zero and size one. The source of truth is
`totalElements`, not the number of rows returned. Six activity requests,
five severity requests and three status requests are issued independently
in parallel. These queries are bounded in response size but are separate
database snapshots; concurrent ingestion and lifecycle changes may produce
temporary differences between panels. A refresh retrieves current values.

The summary cards retain exact all-time log and incident counts, open incidents
and critical open incidents. Total incidents replaces the unavailable aggregate
ML anomaly count because the incident retrieval API has no rule-code filter.
Individual anomaly evidence remains available in the incident investigation
and anomaly screens. No model-specific total is inferred from one page.

## Reliability and accessibility

- Each chart has independent loading, empty, error and retry states.
- A failed request is not converted into zero.
- Counts and percentages appear as text as well as visual bars.
- UTC labels and explicit all-time versus selected-range descriptions distinguish
  different measurement scopes.
- Query keys are grouped under the existing logs and incidents prefixes to
  support cache invalidation after lifecycle changes.

## Verification

From the frontend directory:

```bash
npm run typecheck
npm test
npm run build
npm run dev
```

With the Java backend running, open the overview and verify both time ranges,
refresh, exact counts, and incident links. The synthetic demonstration can
populate realistic-looking events and support end-to-end investigation;
its counts and model scores are demonstration data, not production results.

The chart API tests verify count extraction, filtering, contiguous UTC windows,
and failure propagation. Component tests exercise rendering, range selection,
refresh, empty results and chart-specific retry.
