const DEFAULT_API_BASE_URL = 'http://localhost:8080'

export function getApiBaseUrl(): string {
  const configured = import.meta.env.VITE_API_BASE_URL?.trim()
  const base = configured && configured.length > 0 ? configured : DEFAULT_API_BASE_URL
  return base.replace(/\/+$/, '')
}
