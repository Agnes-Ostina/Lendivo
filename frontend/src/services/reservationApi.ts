import { getApiBaseUrl } from '../config/api'
import { ApiError, type ApiErrorPayload } from '../types/auth'
import type {
  CreateReservationRequest,
  ItemAvailability,
  ReservationDetail,
  ReservationPageResponse,
  ReservationStatus,
  ReservationSummary,
} from '../types/reservation'

function friendlyReservationError(status: number, code: string, fallback?: string): string {
  switch (code) {
    case 'INSUFFICIENT_AVAILABILITY':
      return (
        fallback ??
        'The requested quantity is no longer available for the selected dates. Please check availability again.'
      )
    case 'INVALID_RESERVATION_TRANSITION':
      return fallback ?? 'This status change is not permitted for the reservation.'
    case 'RESERVATION_NOT_FOUND':
      return 'The requested reservation could not be found.'
    case 'MARKETPLACE_ITEM_NOT_FOUND':
      return 'This rental listing is no longer available for reservation.'
    case 'RESERVATION_ACCESS_DENIED':
    case 'ACCESS_DENIED':
      return 'You do not have permission to access or modify this reservation.'
    case 'TOKEN_EXPIRED':
      return 'Your session has expired. Please sign in again.'
    case 'INVALID_TOKEN':
    case 'AUTHENTICATION_REQUIRED':
      return 'Please sign in to continue.'
    case 'VALIDATION_ERROR':
      return fallback && fallback.trim().length > 0 && fallback !== 'Validation failed.'
        ? fallback
        : 'Please review the reservation details and try again.'
    default:
      if (fallback && fallback.trim().length > 0) {
        return fallback
      }
      if (status >= 500) {
        return 'The Lendivo server encountered an unexpected issue. Please try again shortly.'
      }
      return 'Unable to complete the reservation request. Please try again.'
  }
}

async function requestReservationJson<T>(
  path: string,
  accessToken: string | null,
  init: RequestInit = {},
): Promise<T> {
  const url = `${getApiBaseUrl()}${path}`
  const headers = new Headers(init.headers)
  headers.set('Accept', 'application/json')
  if (accessToken) {
    headers.set('Authorization', `Bearer ${accessToken}`)
  }
  if (init.body !== undefined && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json')
  }

  let response: Response
  try {
    response = await fetch(url, { ...init, headers })
  } catch (err) {
    if (err instanceof DOMException && err.name === 'AbortError') {
      throw err
    }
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
      message: friendlyReservationError(response.status, code, errorBody.message),
      status: response.status,
      code,
      fieldErrors: errorBody.fieldErrors ?? {},
    })
  }

  return payload as T
}

export const reservationApi = {
  checkAvailability(
    itemId: string,
    startDate: string,
    endDate: string,
    quantity: number,
    signal?: AbortSignal,
  ): Promise<ItemAvailability> {
    const query = new URLSearchParams({
      startDate,
      endDate,
      quantity: String(quantity),
    })
    return requestReservationJson<ItemAvailability>(
      `/api/rental-items/${encodeURIComponent(itemId)}/availability?${query.toString()}`,
      null,
      { method: 'GET', signal },
    )
  },

  createReservation(
    accessToken: string,
    request: CreateReservationRequest,
  ): Promise<ReservationDetail> {
    return requestReservationJson<ReservationDetail>('/api/reservations', accessToken, {
      method: 'POST',
      body: JSON.stringify({
        items: request.items,
        startDate: request.startDate,
        endDate: request.endDate,
        notes: request.notes?.trim() || undefined,
      }),
    })
  },

  listMyReservations(
    accessToken: string,
    params: { status?: 'ALL' | ReservationStatus; page?: number; size?: number } = {},
  ): Promise<ReservationPageResponse<ReservationSummary>> {
    const query = new URLSearchParams()
    if (params.status && params.status !== 'ALL') {
      query.set('status', params.status)
    }
    if (params.page !== undefined) {
      query.set('page', String(params.page))
    }
    if (params.size !== undefined) {
      query.set('size', String(params.size))
    }
    const qs = query.toString()
    return requestReservationJson<ReservationPageResponse<ReservationSummary>>(
      `/api/reservations/my${qs ? `?${qs}` : ''}`,
      accessToken,
      { method: 'GET' },
    )
  },

  listProviderReservations(
    accessToken: string,
    params: { status?: 'ALL' | ReservationStatus; page?: number; size?: number } = {},
  ): Promise<ReservationPageResponse<ReservationSummary>> {
    const query = new URLSearchParams()
    if (params.status && params.status !== 'ALL') {
      query.set('status', params.status)
    }
    if (params.page !== undefined) {
      query.set('page', String(params.page))
    }
    if (params.size !== undefined) {
      query.set('size', String(params.size))
    }
    const qs = query.toString()
    return requestReservationJson<ReservationPageResponse<ReservationSummary>>(
      `/api/provider/reservations${qs ? `?${qs}` : ''}`,
      accessToken,
      { method: 'GET' },
    )
  },

  getReservationDetail(accessToken: string, reservationId: string): Promise<ReservationDetail> {
    return requestReservationJson<ReservationDetail>(
      `/api/reservations/${encodeURIComponent(reservationId)}`,
      accessToken,
      { method: 'GET' },
    )
  },

  cancelReservation(
    accessToken: string,
    reservationId: string,
    reason?: string,
  ): Promise<ReservationDetail> {
    return requestReservationJson<ReservationDetail>(
      `/api/reservations/${encodeURIComponent(reservationId)}/cancel`,
      accessToken,
      {
        method: 'POST',
        body: JSON.stringify({ reason: reason?.trim() || undefined }),
      },
    )
  },

  transitionStatus(
    accessToken: string,
    reservationId: string,
    targetStatus: ReservationStatus,
    note?: string,
  ): Promise<ReservationDetail> {
    return requestReservationJson<ReservationDetail>(
      `/api/reservations/${encodeURIComponent(reservationId)}/status`,
      accessToken,
      {
        method: 'PATCH',
        body: JSON.stringify({
          targetStatus,
          note: note?.trim() || undefined,
        }),
      },
    )
  },
}
