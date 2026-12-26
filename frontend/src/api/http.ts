export class ApiError extends Error {
  readonly status?: number

  constructor(message: string, status?: number) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

export function isRecord(
  value: unknown,
): value is Record<string, unknown> {
  return (
    typeof value === 'object' &&
    value !== null &&
    !Array.isArray(value)
  )
}

export async function requestJson(
  path: string,
  signal?: AbortSignal,
): Promise<unknown> {
  let response: Response

  try {
    response = await fetch(path, {
      method: 'GET',
      headers: {
        Accept: 'application/json',
      },
      cache: 'no-store',
      signal,
    })
  } catch (error) {
    if (signal?.aborted) {
      throw error
    }

    throw new ApiError('Unable to connect to the backend.')
  }

  if (!response.ok) {
    let message = `Backend request failed (HTTP ${response.status}).`

    if (response.status === 400) {
      const body: unknown = await response.json().catch(() => null)

      if (isRecord(body) && typeof body.message === 'string') {
        message = body.message.slice(0, 300)
      }
    }

    throw new ApiError(message, response.status)
  }

  try {
    return await response.json()
  } catch (error) {
    if (signal?.aborted) {
      throw error
    }

    throw new ApiError('The backend returned an invalid JSON response.')
  }
}
