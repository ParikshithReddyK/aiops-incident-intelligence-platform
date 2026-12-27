import { ApiError, isRecord, requestJson } from './http'
import { isIncidentId } from './incidentDetails'
import {
  METRIC_STATUSES, ASSESSMENT_STATUSES, DETECTOR_STATUSES,
  STATISTICAL_OUTCOMES, HYBRID_MODES, HYBRID_DECISIONS,
  HYBRID_TRIGGERS, MODEL_FEATURES, CAUSE_CATEGORIES,
} from '../types/intelligence'
import type {
  AnomalyEvidence, EvidenceWindow, FeatureVector, MetricAssessment,
  StatisticalAssessment, ModelPrediction, ModelAssessment,
  HybridEvidencePayload, RootCauseEvidence, RootCauseCandidate,
  RootCauseResult, RootCauseAnalysis, RcaCorrelationSummary,
} from '../types/intelligence'

function nonBlank(value: unknown): value is string {
  return typeof value === 'string' && value.trim().length > 0
}

function finite(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value)
}

function nonNegative(value: unknown): value is number {
  return finite(value) && value >= 0
}

function count(value: unknown): value is number {
  return nonNegative(value) && Number.isSafeInteger(value)
}

function unit(value: unknown): value is number {
  return nonNegative(value) && value <= 1
}

function instant(value: unknown): value is string {
  return typeof value === 'string' &&
    /(?:Z|[+-]\d{2}:\d{2})$/.test(value) &&
    Number.isFinite(Date.parse(value))
}

function oneOf<T extends string>(
  value: unknown, choices: readonly T[],
): value is T {
  return typeof value === 'string' &&
    choices.some((choice) => choice === value)
}

function arrayOf<T>(
  value: unknown, check: (item: unknown) => item is T,
): value is T[] {
  return Array.isArray(value) && value.every(check)
}

function nullable<T>(
  value: unknown, check: (item: unknown) => item is T,
): value is T | null | undefined {
  return value == null || check(value)
}

function httpStatus(value: unknown): value is number {
  return count(value) && value >= 100 && value <= 599
}

function matchesId(value: unknown, id: string): boolean {
  return typeof value === 'string' &&
    isIncidentId(value) && value.toLowerCase() === id
}

function isWindow(value: unknown): value is EvidenceWindow {
  return isRecord(value) && nonBlank(value.serviceName) &&
    instant(value.windowStart) && instant(value.windowEnd) &&
    Date.parse(value.windowEnd) > Date.parse(value.windowStart)
}

function sameWindow(a: EvidenceWindow, b: EvidenceWindow): boolean {
  return a.serviceName === b.serviceName &&
    Date.parse(a.windowStart) === Date.parse(b.windowStart) &&
    Date.parse(a.windowEnd) === Date.parse(b.windowEnd)
}

function isFeatures(value: unknown): value is FeatureVector {
  if (!isRecord(value) || !isWindow(value)) return false
  return finite(value.durationSeconds) && value.durationSeconds > 0 &&
    count(value.totalLogs) && count(value.errorCount) &&
    count(value.warningCount) &&
    value.errorCount + value.warningCount <= value.totalLogs &&
    unit(value.errorRate) && unit(value.warningRate) &&
    nonNegative(value.logsPerMinute) && count(value.uniqueMessageTemplates) &&
    value.uniqueMessageTemplates <= value.totalLogs &&
    isRecord(value.severityCounts) && Object.values(value.severityCounts).every(count)
}

function isMetric(value: unknown): value is MetricAssessment {
  return isRecord(value) && nonBlank(value.metric) &&
    oneOf(value.status, METRIC_STATUSES) &&
    finite(value.currentValue) && count(value.baselineSamples) &&
    nullable(value.baselineMean, finite) &&
    nullable(value.baselineStdDev, nonNegative) &&
    nullable(value.delta, finite) && nullable(value.zScore, finite) &&
    nonNegative(value.minimumIncrease) && nonBlank(value.reason)
}

function isStatistical(value: unknown): value is StatisticalAssessment {
  return isRecord(value) && nonBlank(value.serviceName) &&
    oneOf(value.status, ASSESSMENT_STATUSES) &&
    typeof value.isAnomaly === 'boolean' &&
    value.isAnomaly === (value.status === 'ANOMALY_DETECTED') &&
    typeof value.assessmentComplete === 'boolean' &&
    nonNegative(value.zThreshold) && isFeatures(value.current) &&
    value.current.serviceName === value.serviceName &&
    arrayOf(value.assessments, isMetric)
}

function isPrediction(value: unknown): value is ModelPrediction {
  if (!isRecord(value) || !isWindow(value) || !isRecord(value.features)) return false
  const features = value.features
  return nonBlank(value.algorithm) && nonBlank(value.modelVersion) &&
    nonBlank(value.featureSchemaVersion) && unit(value.anomalyScore) &&
    unit(value.threshold) && typeof value.isAnomaly === 'boolean' &&
    value.isAnomaly === (value.anomalyScore >= value.threshold) &&
    Object.keys(features).length === MODEL_FEATURES.length &&
    MODEL_FEATURES.every((key) =>
      key === 'logs_per_minute'
        ? nonNegative(features[key])
        : unit(features[key]),
    )
}

function isModel(value: unknown): value is ModelAssessment {
  if (!isRecord(value) || !oneOf(value.status, DETECTOR_STATUSES) ||
    !nullable(value.prediction, isPrediction) ||
    !nullable(value.httpStatus, httpStatus)) return false
  const successful = value.status === 'NORMAL' || value.status === 'ANOMALOUS'
  return successful === (value.prediction != null) &&
    (value.prediction == null ||
      value.prediction.isAnomaly === (value.status === 'ANOMALOUS')) &&
    (value.status === 'HTTP_ERROR') === (value.httpStatus != null)
}

function isHybrid(value: unknown): value is HybridEvidencePayload {
  if (!isRecord(value) || !nonBlank(value.schemaVersion) ||
    !oneOf(value.mode, HYBRID_MODES) || !isFeatures(value.current) ||
    !oneOf(value.statisticalOutcome, STATISTICAL_OUTCOMES) ||
    !oneOf(value.statisticalStatus, DETECTOR_STATUSES) ||
    !nullable(value.statisticalHttpStatus, httpStatus) ||
    !nullable(value.statisticalAssessment, isStatistical) ||
    !isModel(value.model) || !oneOf(value.decision, HYBRID_DECISIONS) ||
    !oneOf(value.trigger, HYBRID_TRIGGERS)) return false

  return (value.decision === 'ANOMALY_DETECTED') === (value.trigger !== 'NONE') &&
    (value.mode === 'HYBRID' || !['MODEL', 'BOTH'].includes(value.trigger)) &&
    (value.statisticalAssessment == null ||
      sameWindow(value.current, value.statisticalAssessment.current)) &&
    (value.model.prediction == null ||
      sameWindow(value.current, value.model.prediction))
}

function requireId(id: string): string {
  if (!isIncidentId(id)) throw new ApiError('Invalid incident ID.')
  return id.toLowerCase()
}

function invalidEvidence(): never {
  throw new ApiError('The backend returned invalid anomaly evidence.')
}

function evidenceMetadata(value: unknown, id: string) {
  if (!isRecord(value) || !matchesId(value.incidentId, id) ||
    !nonBlank(value.algorithm) || !instant(value.recordedAt)) invalidEvidence()
  return { incidentId: id, algorithm: value.algorithm, recordedAt: value.recordedAt }
}

function isMissing(error: unknown): boolean {
  return error instanceof ApiError && error.status === 404
}

export async function getAnomalyEvidence(
  incidentId: string, signal?: AbortSignal,
): Promise<AnomalyEvidence | null> {
  const id = requireId(incidentId)
  const base = '/api/v1/incidents/' + encodeURIComponent(id)
  try {
    const response = await requestJson(base + '/hybrid-evidence', signal)
    const metadata = evidenceMetadata(response, id)
    if (!isRecord(response) || !isHybrid(response.evidence)) invalidEvidence()
    return { ...metadata, kind: 'HYBRID', evidence: response.evidence }
  } catch (error) {
    // Only an absent record permits fallback. Do not conceal detector API
    // outages, malformed payloads, authorization errors, or aborted requests.
    if (!isMissing(error) || signal?.aborted) throw error
  }

  try {
    const response = await requestJson(base + '/anomaly-evidence', signal)
    const metadata = evidenceMetadata(response, id)
    if (!isRecord(response) || !isStatistical(response.assessment)) invalidEvidence()
    return { ...metadata, kind: 'STATISTICAL', assessment: response.assessment }
  } catch (error) {
    if (isMissing(error) && !signal?.aborted) return null
    throw error
  }
}

function isCauseEvidence(value: unknown): value is RootCauseEvidence {
  return isRecord(value) && typeof value.logId === 'string' &&
    isIncidentId(value.logId) && oneOf(value.level, ['WARN', 'ERROR'] as const) &&
    instant(value.timestamp) && nonBlank(value.indicator)
}

function isCandidate(value: unknown): value is RootCauseCandidate {
  return isRecord(value) && oneOf(value.category, CAUSE_CATEGORIES) &&
    nonBlank(value.serviceName) && nonBlank(value.title) &&
    count(value.score) && value.score <= 100 &&
    count(value.supportingLogCount) && count(value.errorLogCount) &&
    count(value.warningLogCount) &&
    instant(value.firstObservedAt) && instant(value.lastObservedAt) &&
    Date.parse(value.firstObservedAt) <= Date.parse(value.lastObservedAt) &&
    arrayOf(value.evidence, isCauseEvidence) &&
    arrayOf(value.investigationSteps, nonBlank)
}

function isResult(value: unknown, id: string): value is RootCauseResult {
  return isRecord(value) && isWindow(value) && matchesId(value.incidentId, id) &&
    arrayOf(value.relatedServices, nonBlank) &&
    oneOf(value.status, ['CANDIDATES_FOUND', 'INSUFFICIENT_EVIDENCE'] as const) &&
    count(value.suppliedLogCount) && count(value.eligibleLogCount) &&
    count(value.matchedLogCount) && count(value.unmatchedLogCount) &&
    count(value.totalCandidateCount) && arrayOf(value.candidates, isCandidate) &&
    value.totalCandidateCount >= value.candidates.length &&
    (value.status === 'CANDIDATES_FOUND'
      ? value.candidates.length > 0
      : value.candidates.length === 0 && value.totalCandidateCount === 0)
}

function isCorrelation(value: unknown, id: string): value is RcaCorrelationSummary {
  return isRecord(value) && isWindow(value) && matchesId(value.incidentId, id) &&
    count(value.maxGapMinutes) && nonBlank(value.correlationType) &&
    count(value.totalElements)
}

function isRootCause(value: unknown, id: string): value is RootCauseAnalysis {
  if (!isRecord(value) || !isWindow(value) || !matchesId(value.incidentId, id) ||
    value.scope !== 'TARGET_SERVICE_INCIDENT_WINDOW' ||
    !oneOf(value.logCollectionStatus, ['COMPLETE', 'LIMIT_EXCEEDED'] as const) ||
    !count(value.collectedLogCount) || !count(value.maximumLogSignals) ||
    value.maximumLogSignals === 0 || !isCorrelation(value.correlation, id) ||
    !sameWindow(value, value.correlation)) return false

  if (value.logCollectionStatus === 'LIMIT_EXCEEDED') return value.analysis == null
  return value.collectedLogCount <= value.maximumLogSignals &&
    isResult(value.analysis, id) && sameWindow(value, value.analysis) &&
    value.analysis.suppliedLogCount === value.collectedLogCount
}

export async function getRootCauseAnalysis(
  incidentId: string, signal?: AbortSignal,
): Promise<RootCauseAnalysis> {
  const id = requireId(incidentId)
  const response = await requestJson(
    '/api/v1/incidents/' + encodeURIComponent(id) + '/root-cause-analysis',
    signal,
  )
  if (!isRootCause(response, id)) {
    throw new ApiError('The backend returned invalid root cause analysis.')
  }
  return response
}
