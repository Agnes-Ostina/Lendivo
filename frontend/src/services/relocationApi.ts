import { getApiBaseUrl } from '../config/api'
import { ApiError, type ApiErrorPayload } from '../types/auth'
import type {
  ConvertToInventoryInput,
  CreateRelocationOfferInput,
  CreateRelocationSubmissionInput,
  InventoryConversionResult,
  ParticipatingShop,
  RelocationSubmissionDetail,
  RelocationSubmissionImage,
  RelocationSubmissionStatus,
  RelocationSubmissionSummary,
} from '../types/relocation'

function friendlyRelocationError(status: number, code: string, fallback?: string): string {
  switch (code) {
    case 'RELOCATION_SUBMISSION_NOT_FOUND':
      return 'The requested relocation submission could not be found.'
    case 'RELOCATION_OFFER_NOT_FOUND':
      return 'The requested offer could not be found.'
    case 'RELOCATION_ACCESS_DENIED':
    case 'ACCESS_DENIED':
      return fallback ?? 'You do not have permission to access or modify this relocation submission.'
    case 'RELOCATION_CONFLICT':
      return fallback ?? 'This action is not allowed in the submission’s current status.'
    case 'TOKEN_EXPIRED':
      return 'Your session has expired. Please sign in again.'
    case 'INVALID_TOKEN':
    case 'AUTHENTICATION_REQUIRED':
      return 'Please sign in to continue.'
    case 'VALIDATION_ERROR':
      return fallback && fallback.trim().length > 0 && fallback !== 'Validation failed.'
        ? fallback
        : 'Please review the highlighted relocation fields and try again.'
    default:
      if (fallback && fallback.trim().length > 0) {
        return fallback
      }
      if (status >= 500) {
        return 'The Lendivo server encountered an unexpected issue. Please try again shortly.'
      }
      return 'Unable to complete the relocation request. Please try again.'
  }
}

async function requestRelocationJson<T>(
  path: string,
  accessToken: string,
  init: RequestInit = {},
): Promise<T> {
  const url = `${getApiBaseUrl()}${path}`
  const headers = new Headers(init.headers)
  headers.set('Accept', 'application/json')
  headers.set('Authorization', `Bearer ${accessToken}`)
  const isFormData = typeof FormData !== 'undefined' && init.body instanceof FormData
  if (init.body !== undefined && !isFormData && !headers.has('Content-Type')) {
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

  if (response.status === 204) {
    return undefined as T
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
    const errorPayload = (payload ?? {}) as Partial<ApiErrorPayload>
    const code = errorPayload.code ?? 'REQUEST_FAILED'
    throw new ApiError({
      message: friendlyRelocationError(response.status, code, errorPayload.message),
      status: response.status,
      code,
      fieldErrors: errorPayload.fieldErrors,
    })
  }

  return payload as T
}

export async function listParticipatingShops(accessToken: string): Promise<ParticipatingShop[]> {
  return requestRelocationJson<ParticipatingShop[]>(
    '/api/relocation/participating-shops',
    accessToken,
    { method: 'GET' },
  )
}

export async function createRelocationSubmission(
  accessToken: string,
  input: CreateRelocationSubmissionInput,
): Promise<RelocationSubmissionDetail> {
  return requestRelocationJson<RelocationSubmissionDetail>(
    '/api/relocation/submissions',
    accessToken,
    { method: 'POST', body: JSON.stringify(input) },
  )
}

export async function listMyRelocationSubmissions(
  accessToken: string,
  status?: RelocationSubmissionStatus | 'ALL',
): Promise<RelocationSubmissionSummary[]> {
  const qs = status && status !== 'ALL' ? `?status=${encodeURIComponent(status)}` : ''
  return requestRelocationJson<RelocationSubmissionSummary[]>(
    `/api/relocation/submissions/my${qs}`,
    accessToken,
    { method: 'GET' },
  )
}

export async function getRelocationSubmissionDetail(
  accessToken: string,
  submissionId: string,
): Promise<RelocationSubmissionDetail> {
  return requestRelocationJson<RelocationSubmissionDetail>(
    `/api/relocation/submissions/${submissionId}`,
    accessToken,
    { method: 'GET' },
  )
}

export async function uploadRelocationSubmissionImages(
  accessToken: string,
  submissionId: string,
  files: File[],
): Promise<RelocationSubmissionImage[]> {
  const formData = new FormData()
  for (const file of files) {
    formData.append('files', file)
  }
  return requestRelocationJson<RelocationSubmissionImage[]>(
    `/api/relocation/submissions/${submissionId}/images`,
    accessToken,
    { method: 'POST', body: formData },
  )
}

export async function provideRelocationMoreInfo(
  accessToken: string,
  submissionId: string,
  responseMessage: string,
): Promise<RelocationSubmissionDetail> {
  return requestRelocationJson<RelocationSubmissionDetail>(
    `/api/relocation/submissions/${submissionId}/respond-info`,
    accessToken,
    { method: 'POST', body: JSON.stringify({ responseMessage }) },
  )
}

export async function acceptRelocationOffer(
  accessToken: string,
  submissionId: string,
  offerId: string,
  responseNote?: string,
): Promise<RelocationSubmissionDetail> {
  return requestRelocationJson<RelocationSubmissionDetail>(
    `/api/relocation/submissions/${submissionId}/offers/${offerId}/accept`,
    accessToken,
    { method: 'POST', body: JSON.stringify({ responseNote: responseNote || undefined }) },
  )
}

export async function declineRelocationOffer(
  accessToken: string,
  submissionId: string,
  offerId: string,
  responseNote?: string,
): Promise<RelocationSubmissionDetail> {
  return requestRelocationJson<RelocationSubmissionDetail>(
    `/api/relocation/submissions/${submissionId}/offers/${offerId}/decline`,
    accessToken,
    { method: 'POST', body: JSON.stringify({ responseNote: responseNote || undefined }) },
  )
}

export async function withdrawRelocationSubmission(
  accessToken: string,
  submissionId: string,
  reason?: string,
): Promise<RelocationSubmissionDetail> {
  return requestRelocationJson<RelocationSubmissionDetail>(
    `/api/relocation/submissions/${submissionId}/withdraw`,
    accessToken,
    { method: 'POST', body: JSON.stringify({ reason: reason || undefined }) },
  )
}

export async function listShopRelocationSubmissions(
  accessToken: string,
  filters?: { shopId?: string; status?: RelocationSubmissionStatus | 'ALL' },
): Promise<RelocationSubmissionSummary[]> {
  const params = new URLSearchParams()
  if (filters?.shopId) params.set('shopId', filters.shopId)
  if (filters?.status && filters.status !== 'ALL') params.set('status', filters.status)
  const qs = params.toString() ? `?${params.toString()}` : ''
  return requestRelocationJson<RelocationSubmissionSummary[]>(
    `/api/relocation/shop/submissions${qs}`,
    accessToken,
    { method: 'GET' },
  )
}

export async function startRelocationReview(
  accessToken: string,
  submissionId: string,
  reason?: string,
): Promise<RelocationSubmissionDetail> {
  return requestRelocationJson<RelocationSubmissionDetail>(
    `/api/relocation/submissions/${submissionId}/start-review`,
    accessToken,
    { method: 'POST', body: JSON.stringify({ reason: reason || undefined }) },
  )
}

export async function requestRelocationMoreInfo(
  accessToken: string,
  submissionId: string,
  message: string,
): Promise<RelocationSubmissionDetail> {
  return requestRelocationJson<RelocationSubmissionDetail>(
    `/api/relocation/submissions/${submissionId}/request-info`,
    accessToken,
    { method: 'POST', body: JSON.stringify({ message }) },
  )
}

export async function createRelocationOffer(
  accessToken: string,
  submissionId: string,
  input: CreateRelocationOfferInput,
): Promise<RelocationSubmissionDetail> {
  return requestRelocationJson<RelocationSubmissionDetail>(
    `/api/relocation/submissions/${submissionId}/offers`,
    accessToken,
    { method: 'POST', body: JSON.stringify(input) },
  )
}

export async function shopAcceptRelocationSubmission(
  accessToken: string,
  submissionId: string,
  reason?: string,
): Promise<RelocationSubmissionDetail> {
  return requestRelocationJson<RelocationSubmissionDetail>(
    `/api/relocation/submissions/${submissionId}/shop-accept`,
    accessToken,
    { method: 'POST', body: JSON.stringify({ reason: reason || undefined }) },
  )
}

export async function rejectRelocationSubmission(
  accessToken: string,
  submissionId: string,
  reason: string,
): Promise<RelocationSubmissionDetail> {
  return requestRelocationJson<RelocationSubmissionDetail>(
    `/api/relocation/submissions/${submissionId}/reject`,
    accessToken,
    { method: 'POST', body: JSON.stringify({ reason }) },
  )
}

export async function convertRelocationToInventory(
  accessToken: string,
  submissionId: string,
  input: ConvertToInventoryInput,
): Promise<InventoryConversionResult> {
  return requestRelocationJson<InventoryConversionResult>(
    `/api/relocation/submissions/${submissionId}/convert-to-inventory`,
    accessToken,
    { method: 'POST', body: JSON.stringify(input) },
  )
}
