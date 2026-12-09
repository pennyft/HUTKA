/** Формат ошибок бэка: { timestamp, status, message, fields? }. message на русском, его можно показывать как есть. */
export interface ApiErrorBody {
  timestamp?: string
  status?: number
  message?: string
  fields?: Record<string, string>
}

export class ApiError extends Error {
  status: number
  fields?: Record<string, string>

  constructor(status: number, message: string, fields?: Record<string, string>) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.fields = fields
  }
}

export async function toApiError(res: Response): Promise<ApiError> {
  let body: ApiErrorBody | undefined
  try {
    body = (await res.json()) as ApiErrorBody
  } catch {
    // тело не JSON или пустое
  }
  return new ApiError(res.status, body?.message || `Ошибка ${res.status}`, body?.fields)
}

export function errorMessage(e: unknown): string {
  if (e instanceof ApiError && e.fields) {
    const details = [...new Set(Object.values(e.fields).filter((value) => typeof value === 'string' && value.trim()))]
    if (details.length) return details.join('. ')
  }
  return e instanceof Error ? e.message : 'Что-то пошло не так'
}

export function requestFieldErrors<K extends string>(error: unknown, keys: readonly K[]): Partial<Record<K, string>> {
  if (!(error instanceof ApiError) || !error.fields) return {}
  const result: Partial<Record<K, string>> = {}
  for (const key of keys) {
    const message = error.fields[key]
    if (typeof message === 'string' && message) result[key] = message
  }
  return result
}
