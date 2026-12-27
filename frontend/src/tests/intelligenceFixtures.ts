import type {
  FeatureVector, StatisticalAssessment, ModelPrediction,
  HybridEvidencePayload, RootCauseAnalysis, RootCauseCandidate,
} from '../types/intelligence'

export const INTELLIGENCE_ID = '123e4567-e89b-12d3-a456-426614174001'
export const WINDOW = {
  serviceName: 'payment-service',
  windowStart: '2026-12-26T04:00:00Z',
  windowEnd: '2026-12-26T04:05:00Z',
}
export const FEATURES: FeatureVector = {
  ...WINDOW, durationSeconds: 300,
  totalLogs: 50, errorCount: 40, warningCount: 5,
  errorRate: .8, warningRate: .1, logsPerMinute: 10,
  uniqueMessageTemplates: 5,
  severityCounts: { TRACE: 0, DEBUG: 0, INFO: 5, WARN: 5, ERROR: 40 },
}
export const STATISTICAL: StatisticalAssessment = {
  serviceName: WINDOW.serviceName, status: 'ANOMALY_DETECTED',
  isAnomaly: true, assessmentComplete: true, zThreshold: 3,
  current: FEATURES,
  assessments: [{
    metric: 'error_rate', status: 'ANOMALOUS', currentValue: .8,
    baselineSamples: 12, baselineMean: .1, baselineStdDev: .1,
    delta: .7, zScore: 7, minimumIncrease: .1,
    reason: 'Synthetic test: error rate exceeds historical baseline.',
  }],
}
export const PREDICTION: ModelPrediction = {
  ...WINDOW, algorithm: 'IsolationForest', modelVersion: '1.0',
  featureSchemaVersion: '1.0', anomalyScore: .72, threshold: .55,
  isAnomaly: true,
  features: { error_rate: .8, warning_rate: .1, logs_per_minute: 10, unique_template_ratio: .1 },
}
const HYBRID: HybridEvidencePayload = {
  schemaVersion: '1.0', mode: 'HYBRID', current: FEATURES,
  statisticalOutcome: 'ASSESSED', statisticalStatus: 'ANOMALOUS',
  statisticalHttpStatus: null, statisticalAssessment: STATISTICAL,
  model: { status: 'ANOMALOUS', prediction: PREDICTION, httpStatus: null },
  decision: 'ANOMALY_DETECTED', trigger: 'BOTH',
}
export const HYBRID_RESPONSE = {
  incidentId: INTELLIGENCE_ID, algorithm: 'HYBRID',
  recordedAt: '2026-12-26T04:05:01Z', evidence: HYBRID,
}
export const LEGACY_RESPONSE = {
  incidentId: INTELLIGENCE_ID, algorithm: 'STATISTICAL_BASELINE',
  recordedAt: '2026-12-26T04:05:01Z', assessment: STATISTICAL,
}
const CANDIDATE: RootCauseCandidate = {
  category: 'DATABASE_CONNECTIVITY',
  serviceName: WINDOW.serviceName,
  title: 'Database connection failures', score: 85,
  supportingLogCount: 4, errorLogCount: 3, warningLogCount: 1,
  firstObservedAt: '2026-12-26T04:01:00Z',
  lastObservedAt: '2026-12-26T04:02:00Z',
  evidence: [{
    logId: '123e4567-e89b-12d3-a456-426614174000',
    level: 'ERROR', timestamp: '2026-12-26T04:01:00Z',
    indicator: 'Connection refused',
  }],
  investigationSteps: ['Verify database connectivity from the application.'],
}
const RCA_BASE = {
  ...WINDOW, incidentId: INTELLIGENCE_ID,
  scope: 'TARGET_SERVICE_INCIDENT_WINDOW',
  maximumLogSignals: 5000,
  correlation: {
    ...WINDOW, incidentId: INTELLIGENCE_ID,
    maxGapMinutes: 10, correlationType: 'SAME_SERVICE_TEMPORAL_PROXIMITY',
    totalElements: 1,
  },
} as const
export const RCA_RESPONSE: RootCauseAnalysis = {
  ...RCA_BASE, logCollectionStatus: 'COMPLETE', collectedLogCount: 5,
  analysis: {
    ...WINDOW, incidentId: INTELLIGENCE_ID, relatedServices: [],
    status: 'CANDIDATES_FOUND', suppliedLogCount: 5,
    eligibleLogCount: 5, matchedLogCount: 4, unmatchedLogCount: 1,
    totalCandidateCount: 1, candidates: [CANDIDATE],
  },
}
export const RCA_EMPTY: RootCauseAnalysis = {
  ...RCA_BASE, logCollectionStatus: 'COMPLETE', collectedLogCount: 0,
  analysis: {
    ...WINDOW, incidentId: INTELLIGENCE_ID, relatedServices: [],
    status: 'INSUFFICIENT_EVIDENCE', suppliedLogCount: 0,
    eligibleLogCount: 0, matchedLogCount: 0, unmatchedLogCount: 0,
    totalCandidateCount: 0, candidates: [],
  },
}
export const RCA_LIMITED: RootCauseAnalysis = {
  ...RCA_BASE, logCollectionStatus: 'LIMIT_EXCEEDED', collectedLogCount: 5001,
  analysis: null,
}
