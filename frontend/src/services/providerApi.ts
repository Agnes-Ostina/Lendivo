import { getApiBaseUrl } from '../config/api'
import { ApiError, type ApiErrorPayload } from '../types/auth'
import type {
  CreateProviderProfileRequest,
  ProviderOnboardingStatus,
  ProviderProfile,
  ProviderType,
  UpdateProviderProfileRequest,
} from '../types/provider'

function friendlyProviderError(status: number, code: string, fallback?: string): string {
  switch (code) {
    case 'DUPLICATE_PROVIDER_PROFILE':
      return 'A provider profile already exists for this account.'
    case 'PROVIDER_PROFILE_NOT_FOUND':
      return 'Your provider profile has not been set up yet.'
    case 'PROVIDER_ROLE_MISMATCH':
      return 'Your account role does not permit managing this provider type.'
    case 'PROVIDER_OWNERSHIP_VIOLATION':
      return 'You can only manage your own provider profile.'
    case 'IMMUTABLE_FIELD_UPDATE':
      return fallback && fallback.trim().length > 0
        ? fallback
        : 'Provider type and verification status cannot be changed.'
    case 'ACCESS_DENIED':
      return 'You do not have permission to access provider management.'
    case 'TOKEN_EXPIRED':
      return 'Your session has expired. Please sign in again.'
    case 'INVALID_TOKEN':
    case 'AUTHENTICATION_REQUIRED':
      return 'Your session is no longer valid. Please sign in to continue.'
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

async function requestProviderJson<T>(
  path: string,
  accessToken: string,
  init: RequestInit = {},
): Promise<T> {
  const url = `${getApiBaseUrl()}${path}`
  const headers = new Headers(init.headers)
  headers.set('Accept', 'application/json')
  headers.set('Authorization', `Bearer ${accessToken}`)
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
      message: friendlyProviderError(response.status, code, errorBody.message),
      status: response.status,
      code,
      fieldErrors: errorBody.fieldErrors ?? {},
    })
  }

  return payload as T
}

function queryForType(providerType?: ProviderType): string {
  return providerType ? `?providerType=${encodeURIComponent(providerType)}` : ''
}

function sanitizeOptional(value?: string): string | undefined {
  if (!value) {
    return undefined
  }
  const trimmed = value.trim()
  return trimmed.length > 0 ? trimmed : undefined
}

export const providerApi = {
  getStatus(accessToken: string, providerType?: ProviderType): Promise<ProviderOnboardingStatus> {
    return requestProviderJson<ProviderOnboardingStatus>(
      `/api/providers/profile/status${queryForType(providerType)}`,
      accessToken,
      { method: 'GET' },
    )
  },

  getProfile(accessToken: string, providerType?: ProviderType): Promise<ProviderProfile> {
    return requestProviderJson<ProviderProfile>(
      `/api/providers/profile${queryForType(providerType)}`,
      accessToken,
      { method: 'GET' },
    )
  },

  createProfile(
    accessToken: string,
    request: CreateProviderProfileRequest,
  ): Promise<ProviderProfile> {
    const body: Record<string, string> = {
      providerType: request.providerType,
      displayName: request.displayName.trim(),
      contactEmail: request.contactEmail.trim(),
      contactPhone: request.contactPhone.trim(),
      addressLine: request.addressLine.trim(),
      city: request.city.trim(),
      district: request.district.trim(),
    }
    const contactPerson = sanitizeOptional(request.contactPersonName)
    if (contactPerson) {
      body.contactPersonName = contactPerson
    }
    const postalCode = sanitizeOptional(request.postalCode)
    if (postalCode) {
      body.postalCode = postalCode
    }
    const description = sanitizeOptional(request.description)
    if (description) {
      body.description = description
    }
    const nicNumber = sanitizeOptional(request.nicNumber)
    if (nicNumber) {
      body.nicNumber = nicNumber
    }

    return requestProviderJson<ProviderProfile>('/api/providers/profile', accessToken, {
      method: 'POST',
      body: JSON.stringify(body),
    })
  },

  updateProfile(
    accessToken: string,
    request: UpdateProviderProfileRequest,
    providerType?: ProviderType,
  ): Promise<ProviderProfile> {
    const body: Record<string, string> = {
      displayName: request.displayName.trim(),
      contactEmail: request.contactEmail.trim(),
      contactPhone: request.contactPhone.trim(),
      addressLine: request.addressLine.trim(),
      city: request.city.trim(),
      district: request.district.trim(),
    }
    const contactPerson = sanitizeOptional(request.contactPersonName)
    if (contactPerson) {
      body.contactPersonName = contactPerson
    }
    const postalCode = sanitizeOptional(request.postalCode)
    if (postalCode) {
      body.postalCode = postalCode
    }
    const description = sanitizeOptional(request.description)
    if (description) {
      body.description = description
    }
    const nicNumber = sanitizeOptional(request.nicNumber)
    if (nicNumber) {
      body.nicNumber = nicNumber
    }

    return requestProviderJson<ProviderProfile>(
      `/api/providers/profile${queryForType(providerType)}`,
      accessToken,
      {
        method: 'PUT',
        body: JSON.stringify(body),
      },
    )
  },
}
