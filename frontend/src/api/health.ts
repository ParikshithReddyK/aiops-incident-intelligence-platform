import { ApiError, isRecord, requestJson } from './http'

export interface BackendHealth {
  status: string
}

export async function getBackendHealth(
  signal?: AbortSignal,
): Promise<BackendHealth> {
  const response = await requestJson(
    '/actuator/health',
    signal,
  )

  if (!isRecord(response) || typeof response.status !== 'string') {
    throw new ApiError('Invalid backend health response.')
  }

  return {
    status: response.status,
  }
}
