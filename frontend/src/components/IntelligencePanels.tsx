import { useQuery } from '@tanstack/react-query'
import { getAnomalyEvidence, getRootCauseAnalysis } from '../api/intelligence'
import type {
  AnomalyEvidence, FeatureVector, StatisticalAssessment,
  ModelAssessment, RootCauseAnalysis, RootCauseCandidate,
} from '../types/intelligence'
import type { Incident } from '../types/incidents'
import { UtcTimestamp } from './UtcTimestamp'

function label(value: string) {
  return value.replaceAll('_', ' ').toLowerCase()
}

function number(value: number | null | undefined) {
  return value == null ? 'Unavailable' : value.toLocaleString(undefined, {
    maximumFractionDigits: 6,
  })
}

function rate(value: number) {
  return new Intl.NumberFormat(undefined, {
    style: 'percent', maximumFractionDigits: 2,
  }).format(value)
}

function windowMatches(
  incident: Incident,
  current: { serviceName: string; windowStart: string; windowEnd: string },
) {
  return incident.serviceName === current.serviceName &&
    Date.parse(incident.windowStart) === Date.parse(current.windowStart) &&
    Date.parse(incident.windowEnd) === Date.parse(current.windowEnd)
}

function QueryFailure({ message, retry, busy }: {
  message: string
  retry: () => void
  busy: boolean
}) {
  return (
    <div className="query-error" role="alert">
      <p>{message}</p>
      <button type="button" className="action-button" disabled={busy} onClick={retry}>
        Retry analysis
      </button>
    </div>
  )
}

function FeatureSummary({ features }: { features: FeatureVector }) {
  return (
    <section className="intel-subsection" aria-label="Observed log features">
      <h3>Observed log features</h3>
      <dl className="intel-metrics">
        <div><dt>Total logs</dt><dd>{number(features.totalLogs)}</dd></div>
        <div><dt>Error rate</dt><dd>{rate(features.errorRate)}</dd></div>
        <div><dt>Warning rate</dt><dd>{rate(features.warningRate)}</dd></div>
        <div><dt>Logs per minute</dt><dd>{number(features.logsPerMinute)}</dd></div>
        <div><dt>Message templates</dt><dd>{number(features.uniqueMessageTemplates)}</dd></div>
        <div><dt>Window duration</dt><dd>{number(features.durationSeconds)} s</dd></div>
      </dl>
    </section>
  )
}

function StatisticalPanel({ assessment }: { assessment: StatisticalAssessment }) {
  return (
    <section className="intel-subsection" aria-label="Statistical assessment">
      <div className="intel-section-title">
        <h3>Statistical baseline</h3>
        <span className="intel-tag">{label(assessment.status)}</span>
      </div>
      <p className="intel-muted">
        Z-score threshold: {number(assessment.zThreshold)} · Assessment{' '}
        {assessment.assessmentComplete ? 'complete' : 'incomplete'}
      </p>
      {assessment.assessments.length === 0 ? (
        <p>No per-metric assessments were recorded.</p>
      ) : (
        <div className="intel-table-wrap">
          <table className="intel-table">
            <caption className="intel-sr-only">Statistical metric comparisons</caption>
            <thead>
              <tr>
                <th scope="col">Metric</th><th scope="col">Status</th>
                <th scope="col">Current</th><th scope="col">Baseline mean</th>
                <th scope="col">Std. dev.</th><th scope="col">Samples</th>
                <th scope="col">Z-score</th><th scope="col">Reason</th>
              </tr>
            </thead>
            <tbody>
              {assessment.assessments.map((metric, index) => (
                <tr key={metric.metric + '-' + index}>
                  <th scope="row">{label(metric.metric)}</th>
                  <td>{label(metric.status)}</td>
                  <td>{number(metric.currentValue)}</td>
                  <td>{number(metric.baselineMean)}</td>
                  <td>{number(metric.baselineStdDev)}</td>
                  <td>{number(metric.baselineSamples)}</td>
                  <td>{number(metric.zScore)}</td>
                  <td>{metric.reason}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}

function ModelPanel({ model }: { model: ModelAssessment }) {
  const prediction = model.prediction
  return (
    <section className="intel-subsection" aria-label="Isolation Forest assessment">
      <div className="intel-section-title">
        <h3>Isolation Forest</h3>
        <span className="intel-tag">{label(model.status)}</span>
      </div>
      {prediction == null ? (
        <p>
          No model prediction was recorded.
          {model.httpStatus != null && ' HTTP status: ' + model.httpStatus + '.'}
        </p>
      ) : (
        <>
          <dl className="intel-metrics">
            <div><dt>Model version</dt><dd>{prediction.modelVersion}</dd></div>
            <div><dt>Feature schema</dt><dd>{prediction.featureSchemaVersion}</dd></div>
            <div><dt>Anomaly score</dt><dd>{number(prediction.anomalyScore)}</dd></div>
            <div><dt>Decision threshold</dt><dd>{number(prediction.threshold)}</dd></div>
          </dl>
          <div className="intel-score-track">
            <div
              className="intel-score-fill"
              style={{ width: (prediction.anomalyScore * 100) + '%' }}
            />
            <div
              className="intel-score-threshold"
              style={{ left: (prediction.threshold * 100) + '%' }}
              aria-hidden="true"
            />
          </div>
          <div className="intel-scale"><span>0</span><span>1</span></div>
          <p className="intel-muted">
            Bar: anomaly score. Marker: decision threshold.
            The model classified this window as {prediction.isAnomaly ? 'anomalous' : 'normal'}.
            The score is not a probability.
          </p>
          <dl className="intel-metrics">
            {Object.entries(prediction.features).map(([key, value]) => (
              <div key={key}><dt>{label(key)}</dt><dd>{number(value)}</dd></div>
            ))}
          </dl>
        </>
      )}
    </section>
  )
}

function EvidenceContent({ data }: { data: AnomalyEvidence }) {
  const current = data.kind === 'HYBRID' ? data.evidence.current : data.assessment.current
  return (
    <>
      <dl className="intel-metrics">
        <div><dt>Recorded algorithm</dt><dd>{data.algorithm}</dd></div>
        <div><dt>Recorded at</dt><dd><UtcTimestamp value={data.recordedAt} /></dd></div>
      </dl>
      <FeatureSummary features={current} />
      {data.kind === 'STATISTICAL' ? (
        <>
          <StatisticalPanel assessment={data.assessment} />
          <p className="intel-muted">This legacy evidence record does not contain a model assessment.</p>
        </>
      ) : (
        <>
          <section className="intel-subsection" aria-label="Hybrid decision">
            <h3>Hybrid decision</h3>
            <dl className="intel-metrics">
              <div><dt>Detection mode</dt><dd>{label(data.evidence.mode)}</dd></div>
              <div><dt>Decision</dt><dd>{label(data.evidence.decision)}</dd></div>
              <div><dt>Trigger</dt><dd>{label(data.evidence.trigger)}</dd></div>
              <div><dt>Statistical detector</dt><dd>{label(data.evidence.statisticalStatus)}</dd></div>
              <div><dt>Statistical outcome</dt><dd>{label(data.evidence.statisticalOutcome)}</dd></div>
              <div><dt>Evidence schema</dt><dd>{data.evidence.schemaVersion}</dd></div>
              {data.evidence.statisticalHttpStatus != null && (
                <div><dt>Statistical HTTP status</dt><dd>{data.evidence.statisticalHttpStatus}</dd></div>
              )}
            </dl>
            {data.evidence.mode === 'SHADOW' && (
              <p className="intel-muted">
                Shadow mode records model results without allowing the model to trigger incidents.
              </p>
            )}
          </section>
          {data.evidence.statisticalAssessment != null ? (
            <StatisticalPanel assessment={data.evidence.statisticalAssessment} />
          ) : (
            <p>No statistical baseline assessment was recorded for this window.</p>
          )}
          <ModelPanel model={data.evidence.model} />
        </>
      )}
    </>
  )
}

export function AnomalyEvidencePanel({ incident }: { incident: Incident }) {
  const query = useQuery({
    queryKey: ['incidents', 'anomaly-evidence', incident.id],
    queryFn: ({ signal }) => getAnomalyEvidence(incident.id, signal),
    retry: false,
  })
  return (
    <section className="panel intel-panel" aria-labelledby="anomaly-evidence-title">
      <div className="intel-section-title">
        <h2 id="anomaly-evidence-title">Recorded anomaly evidence</h2>
        <button
          type="button" className="action-button" disabled={query.isFetching}
          onClick={() => void query.refetch()}
        >
          Refresh evidence
        </button>
      </div>
      {query.isPending ? (
        <p role="status">Loading anomaly evidence...</p>
      ) : query.isError ? (
        <QueryFailure message={query.error.message} busy={query.isFetching}
          retry={() => void query.refetch()} />
      ) : query.data == null ? (
        <p role="status">
          No persisted anomaly evidence is available for this incident.
          This does not establish that the incident was normal.
        </p>
      ) : !windowMatches(incident, query.data.kind === 'HYBRID'
        ? query.data.evidence.current : query.data.assessment.current) ? (
        <p role="alert">The evidence service or time window does not match the selected incident.</p>
      ) : (
        <EvidenceContent data={query.data} />
      )}
    </section>
  )
}

function CandidateCard({ candidate, rank }: { candidate: RootCauseCandidate; rank: number }) {
  return (
    <article className="intel-candidate">
      <div className="intel-section-title">
        <h3>{rank}. {candidate.title}</h3>
        <strong className="intel-candidate-score">{candidate.score}/100</strong>
      </div>
      <p className="intel-muted">{label(candidate.category)} · {candidate.serviceName}</p>
      <meter className="intel-meter" min={0} max={100} value={candidate.score}
        aria-label={candidate.title + ' heuristic score'} />
      <dl className="intel-metrics">
        <div><dt>Supporting logs</dt><dd>{number(candidate.supportingLogCount)}</dd></div>
        <div><dt>Error logs</dt><dd>{number(candidate.errorLogCount)}</dd></div>
        <div><dt>Warning logs</dt><dd>{number(candidate.warningLogCount)}</dd></div>
        <div><dt>First observed</dt><dd><UtcTimestamp value={candidate.firstObservedAt} /></dd></div>
        <div><dt>Last observed</dt><dd><UtcTimestamp value={candidate.lastObservedAt} /></dd></div>
      </dl>
      <h4>Evidence</h4>
      {candidate.evidence.length === 0 ? <p>No individual evidence entries returned.</p> : (
        <ul className="intel-evidence-list">
          {candidate.evidence.map((item, index) => (
            <li key={item.logId + '-' + index}>
              <strong>{item.level}: {item.indicator}</strong>
              <span><UtcTimestamp value={item.timestamp} /></span>
              <small>Log ID: {item.logId}</small>
            </li>
          ))}
        </ul>
      )}
      <h4>Suggested investigation steps</h4>
      {candidate.investigationSteps.length === 0 ? <p>No steps returned.</p> : (
        <ol className="intel-steps">
          {candidate.investigationSteps.map((step, index) => (
            <li key={index}>{step}</li>
          ))}
        </ol>
      )}
    </article>
  )
}

function RcaContent({ data }: { data: RootCauseAnalysis }) {
  return (
    <>
      <p className="intel-muted">
        Analysis is limited to the selected service and incident time window.
        Temporal correlation is context, not proof of causation.
      </p>
      <dl className="intel-metrics">
        <div><dt>Collected log signals</dt><dd>{number(data.collectedLogCount)}</dd></div>
        <div><dt>Collection limit</dt><dd>{number(data.maximumLogSignals)}</dd></div>
        <div><dt>Related incidents</dt><dd>{number(data.correlation.totalElements)}</dd></div>
        <div><dt>Correlation gap</dt><dd>{number(data.correlation.maxGapMinutes)} min</dd></div>
      </dl>
      {data.logCollectionStatus === 'LIMIT_EXCEEDED' ? (
        <p className="intel-notice" role="status">
          Evidence collection exceeded its configured limit. Root cause ranking was not performed.
        </p>
      ) : data.analysis == null ? (
        <p role="alert">Analysis results are unavailable.</p>
      ) : (
        <>
          <dl className="intel-metrics">
            <div><dt>Eligible logs</dt><dd>{number(data.analysis.eligibleLogCount)}</dd></div>
            <div><dt>Matched logs</dt><dd>{number(data.analysis.matchedLogCount)}</dd></div>
            <div><dt>Unmatched logs</dt><dd>{number(data.analysis.unmatchedLogCount)}</dd></div>
            <div><dt>Root cause candidates</dt><dd>{number(data.analysis.totalCandidateCount)}</dd></div>
          </dl>
          {data.analysis.status === 'INSUFFICIENT_EVIDENCE' ? (
            <p role="status">Insufficient evidence to rank root cause candidates.</p>
          ) : (
            <>
              <h3>Ranked root cause candidates</h3>
              <p className="intel-muted">
                Showing {data.analysis.candidates.length} of {data.analysis.totalCandidateCount} candidates.
                Scores are heuristic evidence rankings, not probabilities or confirmed root causes.
              </p>
              <div className="intel-candidates">
                {data.analysis.candidates.map((candidate, index) => (
                  <CandidateCard key={candidate.category + '-' + candidate.serviceName + '-' + index}
                    candidate={candidate} rank={index + 1} />
                ))}
              </div>
            </>
          )}
        </>
      )}
    </>
  )
}

export function RootCausePanel({ incident }: { incident: Incident }) {
  const query = useQuery({
    queryKey: ['incidents', 'root-cause-analysis', incident.id],
    queryFn: ({ signal }) => getRootCauseAnalysis(incident.id, signal),
    retry: false,
  })
  return (
    <section className="panel intel-panel" aria-labelledby="rca-title">
      <div className="intel-section-title">
        <h2 id="rca-title">Root cause evidence</h2>
        <button type="button" className="action-button" disabled={query.isFetching}
          onClick={() => void query.refetch()}>
          Refresh analysis
        </button>
      </div>
      {query.isPending ? (
        <p role="status">Collecting root cause evidence...</p>
      ) : query.isError ? (
        <QueryFailure message={query.error.message} busy={query.isFetching}
          retry={() => void query.refetch()} />
      ) : !windowMatches(incident, query.data) ? (
        <p role="alert">The analysis service or time window does not match the selected incident.</p>
      ) : (
        <RcaContent data={query.data} />
      )}
    </section>
  )
}
