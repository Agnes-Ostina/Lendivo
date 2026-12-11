import { getApiBaseUrl } from '../config/api'
import {
  ApiError,
  type ApiErrorPayload,
  type AuthResponse,
  type LoginRequest,
  type RegisterRequest,
  type RoleAccessProbeResponse,
  type RoleCode,
  ROLE_METADATA,
  type UserProfile,
} from '../types/auth'

function friendlyMessageForError(status: number, code: string, fallback?: string): string {
  switch (code) {
    case 'DUPLICATE_EMAIL':
      return 'An account with this email address already exists. Try signing in instead.'
    case 'INVALID_CREDENTIALS':
      return 'Invalid email address or password. Please check your credentials and try again.'
    case 'TOKEN_EXPIRED':
      return 'Your session has expired. Please sign in again.'
    case 'INVALID_TOKEN':
    case 'AUTHENTICATION_REQUIRED':
      return 'Your session is no longer valid. Please sign in to continue.'
    case 'ACCESS_DENIED':
      return 'You do not have permission to access this resource.'
    case 'ROLE_NOT_ALLOWED':
      return 'Public registration is not permitted for the selected role.'
    case 'VALIDATION_ERROR':
      return 'Please review the highlighted fields and try again.'
    default:
      if (fallback && fallback.trim().length > 0) {
        return fallback
      }
      if (status >= 500) {
        return 'The Lendivo server encountered an unexpected issue. Please try again shortly.'
      }
      return 'Unable to complete the request. Please try again.'
  }
}

async function requestJson<T>(path: string, init: RequestInit = {}): Promise<T> {
  const url = `${getApiBaseUrl()}${path}`
  const headers = new Headers(init.headers)
  headers.set('Accept', 'application/json')
  if (init.body !== undefined && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json')
  }

  let response: Response
  try {
    response = await fetch(url, { ...init, headers })
  } catch {
    throw new ApiError({
      message: 'Unable to reach the Lendivo server. Check your network connection and try again.',
      status: 0,
      code: 'NETWORK_ERROR',
      isNetworkError: true,
    })
  }

  let payload: unknown = null
  const contentType = response.headers.get('content-type') ?? ''
  if (contentType.includes('application/json')) {
    try {
      payload = await response.json()
    } catch {
      payload = null
    }
  }

  if (!response.ok) {
    const errorBody = (payload && typeof payload === 'object' ? payload : {}) as ApiErrorPayload
    const code = errorBody.code ?? `HTTP_${response.status}`
    throw new ApiError({
      message: friendlyMessageForError(response.status, code, errorBody.message),
      status: response.status,
      code,
      fieldErrors: errorBody.fieldErrors ?? {},
    })
  }

  return payload as T
}

export const authApi = {
  register(request: RegisterRequest): Promise<UserProfile> {
    const body: Record<string, string> = {
      fullName: request.fullName.trim(),
      email: request.email.trim(),
      password: request.password,
    }
    if (request.phoneNumber && request.phoneNumber.trim().length > 0) {
      body.phoneNumber = request.phoneNumber.trim()
    }
    if (request.role) {
      body.role = request.role
    }
    return requestJson<UserProfile>('/api/auth/register', {
      method: 'POST',
      body: JSON.stringify(body),
    })
  },

  login(request: LoginRequest): Promise<AuthResponse> {
    return requestJson<AuthResponse>('/api/auth/login', {
      method: 'POST',
      body: JSON.stringify({
        email: request.email.trim(),
        password: request.password,
      }),
    })
  },

  getCurrentUser(accessToken: string): Promise<UserProfile> {
    return requestJson<UserProfile>('/api/auth/me', {
      method: 'GET',
      headers: {
        Authorization: `Bearer ${accessToken}`,
      },
    })
  },

  verifyRoleAccess(role: RoleCode, accessToken: string): Promise<RoleAccessProbeResponse> {
    const segment = ROLE_METADATA[role].accessProbeSegment
    return requestJson<RoleAccessProbeResponse>(`/api/auth/access/${segment}`, {
      method: 'GET',
      headers: {
        Authorization: `Bearer ${accessToken}`,
      },
    })
  },
}
