import { getApiBaseUrl } from '../config/api'
import { ApiError, type ApiErrorPayload } from '../types/auth'
import type {
  ConditionInspection,
  CreateInspectionInput,
  InspectionEvidence,
  InspectionType,
  UpdateInspectionInput,
} from '../types/inspection'

function friendlyInspectionError(status: number, code: string, fallback?: string): string {
  switch (code) {
    case 'INSPECTION_NOT_FOUND':
      return 'The requested condition inspection could not be found.'
    case 'RESERVATION_NOT_FOUND':
      return 'The requested reservation could not be found.'
    case 'INSPECTION_ACCESS_DENIED':
    case 'ACCESS_DENIED':
      return fallback ?? 'You do not have permission to access or modify this inspection.'
    case 'DUPLICATE_INSPECTION':
      return fallback ?? 'An inspection of this type already exists for this reservation item.'
    case 'DUPLICATE_ACKNOWLEDGEMENT':
      return fallback ?? 'Your acknowledgement has already been recorded for this inspection.'
    case 'INVALID_INSPECTION_TRANSITION':
      return fallback ?? 'This action is not allowed in the inspection’s current status.'
    case 'FILE_TOO_LARGE':
      return 'Uploaded photo exceeds the 5 MB limit.'
    case 'STORAGE_ERROR':
      return 'Photo storage is temporarily unavailable. Please try again shortly.'
    case 'TOKEN_EXPIRED':
      return 'Your session has expired. Please sign in again.'
    case 'INVALID_TOKEN':
    case 'AUTHENTICATION_REQUIRED':
      return 'Please sign in to continue.'
    case 'VALIDATION_ERROR':
      return fallback && fallback.trim().length > 0 && fallback !== 'Validation failed.'
        ? fallback
        : 'Please review the inspection fields and try again.'
    default:
      if (fallback && fallback.trim().length > 0) {
        return fallback
      }
      if (status >= 500) {
        return 'The Lendivo server encountered an unexpected issue. Please try again shortly.'
      }
      return 'Unable to complete the inspection request. Please try again.'
  }
}

async function requestInspection<T>(
  path: string,
  accessToken: string,
  init: RequestInit = {},
  isMultipart = false,
): Promise<T> {
  const url = `${getApiBaseUrl()}${path}`
  const headers = new Headers(init.headers)
  headers.set('Accept', 'application/json')
  headers.set('Authorization', `Bearer ${accessToken}`)
  if (!isMultipart && init.body !== undefined && !headers.has('Content-Type')) {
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
      message: friendlyInspectionError(response.status, code, errorBody.message),
      status: response.status,
      code,
      fieldErrors: errorBody.fieldErrors ?? {},
    })
  }

  return payload as T
}

function cleanOptional(value?: string): string | undefined {
  if (!value) return undefined
  const trimmed = value.trim()
  return trimmed.length > 0 ? trimmed : undefined
}

export const inspectionApi = {
  listInspections(accessToken: string, reservationId: string): Promise<ConditionInspection[]> {
    return requestInspection<ConditionInspection[]>(
      `/api/reservations/${encodeURIComponent(reservationId)}/inspections`,
      accessToken,
      { method: 'GET' },
    )
  },

  createInspection(
    accessToken: string,
    reservationId: string,
    type: InspectionType,
    input: CreateInspectionInput,
  ): Promise<ConditionInspection> {
    const segment = type === 'PICKUP' ? 'pickup' : 'return'
    return requestInspection<ConditionInspection>(
      `/api/reservations/${encodeURIComponent(reservationId)}/inspections/${segment}`,
      accessToken,
      {
        method: 'POST',
        body: JSON.stringify({
          rentalItemId: input.rentalItemId,
          observedCondition: cleanOptional(input.observedCondition),
          conditionNotes: cleanOptional(input.conditionNotes),
          missingAccessories: cleanOptional(input.missingAccessories),
          remarks: cleanOptional(input.remarks),
        }),
      },
    )
  },

  updateInspection(
    accessToken: string,
    reservationId: string,
    inspectionId: string,
    input: UpdateInspectionInput,
  ): Promise<ConditionInspection> {
    return requestInspection<ConditionInspection>(
      `/api/reservations/${encodeURIComponent(reservationId)}/inspections/${encodeURIComponent(inspectionId)}`,
      accessToken,
      {
        method: 'PUT',
        body: JSON.stringify({
          observedCondition: cleanOptional(input.observedCondition) ?? null,
          conditionNotes: cleanOptional(input.conditionNotes) ?? null,
          missingAccessories: cleanOptional(input.missingAccessories) ?? null,
          remarks: cleanOptional(input.remarks) ?? null,
        }),
      },
    )
  },

  uploadEvidence(
    accessToken: string,
    reservationId: string,
    inspectionId: string,
    files: File[],
    caption?: string,
  ): Promise<InspectionEvidence[]> {
    const formData = new FormData()
    for (const file of files) {
      formData.append('files', file)
    }
    const qs = cleanOptional(caption)
      ? `?caption=${encodeURIComponent(cleanOptional(caption)!)}`
      : ''
    return requestInspection<InspectionEvidence[]>(
      `/api/reservations/${encodeURIComponent(reservationId)}/inspections/${encodeURIComponent(inspectionId)}/evidence${qs}`,
      accessToken,
      {
        method: 'POST',
        body: formData,
      },
      true,
    )
  },

  completeInspection(
    accessToken: string,
    reservationId: string,
    inspectionId: string,
  ): Promise<ConditionInspection> {
    return requestInspection<ConditionInspection>(
      `/api/reservations/${encodeURIComponent(reservationId)}/inspections/${encodeURIComponent(inspectionId)}/complete`,
      accessToken,
      { method: 'POST' },
    )
  },

  acknowledgeAsCustomer(
    accessToken: string,
    reservationId: string,
    inspectionId: string,
    note?: string,
  ): Promise<ConditionInspection> {
    return requestInspection<ConditionInspection>(
      `/api/reservations/${encodeURIComponent(reservationId)}/inspections/${encodeURIComponent(inspectionId)}/acknowledge/customer`,
      accessToken,
      {
        method: 'POST',
        body: JSON.stringify({ note: cleanOptional(note) }),
      },
    )
  },

  acknowledgeAsProvider(
    accessToken: string,
    reservationId: string,
    inspectionId: string,
    note?: string,
  ): Promise<ConditionInspection> {
    return requestInspection<ConditionInspection>(
      `/api/reservations/${encodeURIComponent(reservationId)}/inspections/${encodeURIComponent(inspectionId)}/acknowledge/provider`,
      accessToken,
      {
        method: 'POST',
        body: JSON.stringify({ note: cleanOptional(note) }),
      },
    )
  },
}
