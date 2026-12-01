/**
 * The ONE place where the frontend talks to the backend.
 * In development, VITE_API_BASE_URL is empty, so we call "/api/..." on the same
 * origin (localhost:5173) and the Vite proxy forwards it to Spring Boot (localhost:8080).
 */
const API_BASE_URL: string = import.meta.env.VITE_API_BASE_URL ?? ''

export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

export async function apiGet<T>(path: string, signal?: AbortSignal): Promise<T> {
  const response = await fetch(`${API_BASE_URL}${path}`, {
    headers: { Accept: 'application/json' },
    signal,
  })
  if (!response.ok) {
    throw new ApiError(response.status, `Request to ${path} failed with HTTP ${response.status}`)
  }
  return (await response.json()) as T
}

// ----- Types that mirror the backend's JSON (Java records) -----

export interface ComponentStatus {
  status: 'UP' | 'DOWN'
  detail: string
}

export interface HealthResponse {
  status: 'UP' | 'DOWN'
  service: string
  version: string
  timestamp: string
  database: ComponentStatus
  mlService: ComponentStatus
}

export interface District {
  id: number
  code: string
  nameEn: string
  nameKn: string
}

export const api = {
  health: (signal?: AbortSignal) => apiGet<HealthResponse>('/api/health', signal),
  districts: (signal?: AbortSignal) => apiGet<District[]>('/api/districts', signal),
}
