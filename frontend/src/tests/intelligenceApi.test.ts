import { describe, expect, it, vi } from 'vitest'
import { getAnomalyEvidence, getRootCauseAnalysis } from '../api/intelligence'
import {
  INTELLIGENCE_ID, HYBRID_RESPONSE, LEGACY_RESPONSE,
  RCA_RESPONSE, RCA_EMPTY, RCA_LIMITED,
} from './intelligenceFixtures'

function responses(...items: Response[]) {
  const fetchMock = vi.fn<typeof fetch>()
  items.forEach((item) => fetchMock.mockResolvedValueOnce(item))
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function missing() { return new Response(null, { status: 404 }) }

describe('Intelligence REST contracts', () => {
  it('loads a hybrid evidence record without requesting legacy evidence', async () => {
    const fetchMock = responses(Response.json(HYBRID_RESPONSE))
    await expect(getAnomalyEvidence(INTELLIGENCE_ID))
      .resolves.toMatchObject({ kind: 'HYBRID', evidence: { trigger: 'BOTH' } })
    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(fetchMock.mock.calls[0][0]).toBe('/api/v1/incidents/' + INTELLIGENCE_ID + '/hybrid-evidence')
  })

  it('falls back to statistical evidence only after a hybrid 404', async () => {
    const fetchMock = responses(missing(), Response.json(LEGACY_RESPONSE))
    await expect(getAnomalyEvidence(INTELLIGENCE_ID)).resolves.toMatchObject({ kind: 'STATISTICAL' })
    expect(fetchMock.mock.calls[1][0]).toBe('/api/v1/incidents/' + INTELLIGENCE_ID + '/anomaly-evidence')
  })

  it('returns null when both evidence records are absent', async () => {
    responses(missing(), missing())
    await expect(getAnomalyEvidence(INTELLIGENCE_ID)).resolves.toBeNull()
  })

  it('does not hide server failures behind a legacy fallback', async () => {
    const fetchMock = responses(new Response(null, { status: 503 }))
    await expect(getAnomalyEvidence(INTELLIGENCE_ID)).rejects.toMatchObject({ status: 503 })
    expect(fetchMock).toHaveBeenCalledTimes(1)
  })

  it('rejects a record for a different incident', async () => {
    responses(Response.json({ ...HYBRID_RESPONSE, incidentId: '123e4567-e89b-12d3-a456-426614174002' }))
    await expect(getAnomalyEvidence(INTELLIGENCE_ID)).rejects.toThrow(/invalid anomaly evidence/)
  })

  it('rejects invalid model score and does not fall back', async () => {
    const malformed = structuredClone(HYBRID_RESPONSE)
    malformed.evidence.model.prediction!.anomalyScore = 1.5
    const fetchMock = responses(Response.json(malformed))
    await expect(getAnomalyEvidence(INTELLIGENCE_ID)).rejects.toThrow(/invalid anomaly evidence/)
    expect(fetchMock).toHaveBeenCalledTimes(1)
  })

  it('accepts a hybrid incident with no statistical history', async () => {
    const modelOnly = structuredClone(HYBRID_RESPONSE)
    modelOnly.evidence.statisticalOutcome = 'INSUFFICIENT_HISTORY'
    modelOnly.evidence.statisticalStatus = 'INSUFFICIENT_DATA'
    modelOnly.evidence.statisticalAssessment = null
    modelOnly.evidence.trigger = 'MODEL'
    responses(Response.json(modelOnly))
    await expect(getAnomalyEvidence(INTELLIGENCE_ID)).resolves.toMatchObject({
      kind: 'HYBRID', evidence: { trigger: 'MODEL', statisticalAssessment: null },
    })
  })

  it('accepts a statistical incident when the model failed', async () => {
    const partial = structuredClone(HYBRID_RESPONSE)
    partial.evidence.trigger = 'STATISTICAL'
    partial.evidence.model = { status: 'UNAVAILABLE', prediction: null }
    responses(Response.json(partial))
    await expect(getAnomalyEvidence(INTELLIGENCE_ID)).resolves.toMatchObject({
      kind: 'HYBRID', evidence: { model: { status: 'UNAVAILABLE' } },
    })
  })

  it('rejects invalid incident IDs before making a request', async () => {
    const fetchMock = responses()
    await expect(getAnomalyEvidence('bad-id')).rejects.toThrow(/Invalid incident ID/)
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('passes the abort signal to the RCA request', async () => {
    const fetchMock = responses(Response.json(RCA_RESPONSE))
    const controller = new AbortController()
    await getRootCauseAnalysis(INTELLIGENCE_ID, controller.signal)
    expect(fetchMock).toHaveBeenCalledWith(
      '/api/v1/incidents/' + INTELLIGENCE_ID + '/root-cause-analysis',
      expect.objectContaining({ signal: controller.signal }),
    )
  })

  it('returns the ranked root cause result', async () => {
    responses(Response.json(RCA_RESPONSE))
    await expect(getRootCauseAnalysis(INTELLIGENCE_ID)).resolves.toEqual(RCA_RESPONSE)
  })

  it('accepts insufficient evidence', async () => {
    responses(Response.json(RCA_EMPTY))
    await expect(getRootCauseAnalysis(INTELLIGENCE_ID)).resolves.toMatchObject({
      analysis: { status: 'INSUFFICIENT_EVIDENCE' },
    })
  })

  it('accepts a collection-limit response with no ranking', async () => {
    responses(Response.json(RCA_LIMITED))
    await expect(getRootCauseAnalysis(INTELLIGENCE_ID)).resolves.toMatchObject({
      logCollectionStatus: 'LIMIT_EXCEEDED', analysis: null,
    })
  })

  it('rejects a heuristic score outside the backend scale', async () => {
    const malformed = structuredClone(RCA_RESPONSE)
    malformed.analysis!.candidates[0].score = 101
    responses(Response.json(malformed))
    await expect(getRootCauseAnalysis(INTELLIGENCE_ID)).rejects.toThrow(/invalid root cause analysis/)
  })

  it('rejects inconsistent nested incident windows', async () => {
    const malformed = structuredClone(RCA_RESPONSE)
    malformed.analysis!.windowStart = '2026-12-26T03:00:00Z'
    responses(Response.json(malformed))
    await expect(getRootCauseAnalysis(INTELLIGENCE_ID)).rejects.toThrow(/invalid root cause analysis/)
  })
})
