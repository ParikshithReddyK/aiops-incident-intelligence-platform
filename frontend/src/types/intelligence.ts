export interface EvidenceWindow {
  serviceName: string
  windowStart: string
  windowEnd: string
}

export interface FeatureVector extends EvidenceWindow {
  durationSeconds: number
  totalLogs: number
  errorCount: number
  warningCount: number
  errorRate: number
  warningRate: number
  logsPerMinute: number
  uniqueMessageTemplates: number
  severityCounts: Record<string, number>
}

export const METRIC_STATUSES = ['NORMAL', 'ANOMALOUS', 'INSUFFICIENT_DATA'] as const
export const ASSESSMENT_STATUSES = [
  'NO_ANOMALY_DETECTED', 'ANOMALY_DETECTED', 'INSUFFICIENT_DATA',
] as const
export const DETECTOR_STATUSES = [
  'DISABLED', 'NORMAL', 'ANOMALOUS', 'INSUFFICIENT_DATA', 'INELIGIBLE',
  'HTTP_ERROR', 'UNAVAILABLE', 'PROTOCOL_ERROR', 'FAILED',
] as const
export const STATISTICAL_OUTCOMES = [
  'ASSESSED', 'NO_CURRENT_LOGS', 'INSUFFICIENT_HISTORY',
  'WINDOW_LIMIT_EXCEEDED', 'ANALYSIS_LIMIT_EXCEEDED', 'ML_HTTP_ERROR',
  'ML_UNAVAILABLE', 'ML_PROTOCOL_ERROR', 'ANALYSIS_FAILED',
] as const
export const HYBRID_MODES = ['STATISTICAL_ONLY', 'SHADOW', 'HYBRID'] as const
export const HYBRID_DECISIONS = [
  'ANOMALY_DETECTED', 'NO_ANOMALY_DETECTED', 'INCONCLUSIVE',
] as const
export const HYBRID_TRIGGERS = ['NONE', 'STATISTICAL', 'MODEL', 'BOTH'] as const
export const MODEL_FEATURES = [
  'error_rate', 'warning_rate', 'logs_per_minute', 'unique_template_ratio',
] as const

export interface MetricAssessment {
  metric: string
  status: typeof METRIC_STATUSES[number]
  currentValue: number
  baselineSamples: number
  baselineMean?: number | null
  baselineStdDev?: number | null
  delta?: number | null
  zScore?: number | null
  minimumIncrease: number
  reason: string
}

export interface StatisticalAssessment {
  serviceName: string
  status: typeof ASSESSMENT_STATUSES[number]
  isAnomaly: boolean
  assessmentComplete: boolean
  zThreshold: number
  current: FeatureVector
  assessments: MetricAssessment[]
}

export interface ModelPrediction extends EvidenceWindow {
  algorithm: string
  modelVersion: string
  featureSchemaVersion: string
  anomalyScore: number
  threshold: number
  isAnomaly: boolean
  features: Record<typeof MODEL_FEATURES[number], number>
}

export interface ModelAssessment {
  status: typeof DETECTOR_STATUSES[number]
  prediction?: ModelPrediction | null
  httpStatus?: number | null
}

export interface HybridEvidencePayload {
  schemaVersion: string
  mode: typeof HYBRID_MODES[number]
  current: FeatureVector
  statisticalOutcome: typeof STATISTICAL_OUTCOMES[number]
  statisticalStatus: typeof DETECTOR_STATUSES[number]
  statisticalHttpStatus?: number | null
  statisticalAssessment?: StatisticalAssessment | null
  model: ModelAssessment
  decision: typeof HYBRID_DECISIONS[number]
  trigger: typeof HYBRID_TRIGGERS[number]
}

interface EvidenceMetadata {
  incidentId: string
  algorithm: string
  recordedAt: string
}

export type AnomalyEvidence =
  | (EvidenceMetadata & { kind: 'HYBRID'; evidence: HybridEvidencePayload })
  | (EvidenceMetadata & { kind: 'STATISTICAL'; assessment: StatisticalAssessment })

export const CAUSE_CATEGORIES = [
  'DATABASE_CONNECTIVITY', 'RESOURCE_EXHAUSTION',
  'AUTHENTICATION_AUTHORIZATION', 'NETWORK_CONNECTIVITY',
  'DEPENDENCY_TIMEOUT', 'APPLICATION_FAILURE',
] as const

export interface RootCauseEvidence {
  logId: string
  level: 'WARN' | 'ERROR'
  timestamp: string
  indicator: string
}

export interface RootCauseCandidate {
  category: typeof CAUSE_CATEGORIES[number]
  serviceName: string
  title: string
  score: number
  supportingLogCount: number
  errorLogCount: number
  warningLogCount: number
  firstObservedAt: string
  lastObservedAt: string
  evidence: RootCauseEvidence[]
  investigationSteps: string[]
}

export interface RootCauseResult extends EvidenceWindow {
  incidentId: string
  relatedServices: string[]
  status: 'CANDIDATES_FOUND' | 'INSUFFICIENT_EVIDENCE'
  suppliedLogCount: number
  eligibleLogCount: number
  matchedLogCount: number
  unmatchedLogCount: number
  totalCandidateCount: number
  candidates: RootCauseCandidate[]
}

// RCA only displays the correlation summary; the full correlated incident
// list remains available on the incident investigation page.
export interface RcaCorrelationSummary extends EvidenceWindow {
  incidentId: string
  maxGapMinutes: number
  correlationType: string
  totalElements: number
}

export interface RootCauseAnalysis extends EvidenceWindow {
  incidentId: string
  scope: 'TARGET_SERVICE_INCIDENT_WINDOW'
  logCollectionStatus: 'COMPLETE' | 'LIMIT_EXCEEDED'
  collectedLogCount: number
  maximumLogSignals: number
  correlation: RcaCorrelationSummary
  analysis?: RootCauseResult | null
}
