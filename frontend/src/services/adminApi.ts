import { getApiBaseUrl } from '../config/api'
import type {
  AdminAuditLog,
  AdminDashboardSummary,
  AdminListingDetail,
  AdminListingSummary,
  AdminPageResponse,
  AdminPaymentSummary,
  AdminProviderDetail,
  AdminProviderSummary,
  AdminReservationSummary,
  AdminUserDetail,
  AdminUserSummary,
} from '../types/admin'
import { ApiError, type ApiErrorPayload } from '../types/auth'
import type { PaymentTransaction } from '../types/payment'
import type { ReservationDetail } from '../types/reservation'

function friendlyAdminError(status: number, code: string, fallback?: string): string {
  switch (code) {
    case 'ADMIN_RESOURCE_NOT_FOUND':
      return fallback ?? 'The requested platform record could not be found.'
    case 'ADMIN_ACCESS_DENIED':
    case 'ACCESS_DENIED':
      return 'Administrator privileges are required to access this area.'
    case 'ADMIN_CONFLICT':
      return fallback ?? 'This administrative action is not allowed in the current state.'
    case 'TOKEN_EXPIRED':
      return 'Your session has expired. Please sign in again.'
    case 'INVALID_TOKEN':
    case 'AUTHENTICATION_REQUIRED':
      return 'Please sign in to continue.'
    case 'VALIDATION_ERROR':
      return fallback && fallback.trim().length > 0 && fallback !== 'Validation failed.'
        ? fallback
        : 'Please review the highlighted fields and try again.'
    default:
      if (fallback && fallback.trim().length > 0) return fallback
      if (status >= 500) {
        return 'The Lendivo server encountered an unexpected issue. Please try again shortly.'
      }
      return 'Unable to complete the admin request. Please try again.'
  }
}

async function requestAdminJson<T>(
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
    const errorPayload = (payload ?? {}) as Partial<ApiErrorPayload>
    const code = errorPayload.code ?? 'REQUEST_FAILED'
    throw new ApiError({
      message: friendlyAdminError(response.status, code, errorPayload.message),
      status: response.status,
      code,
      fieldErrors: errorPayload.fieldErrors,
    })
  }

  return payload as T
}

function buildQuery(params: Record<string, string | number | undefined>): string {
  const sp = new URLSearchParams()
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== '' && v !== 'ALL') {
      sp.set(k, String(v))
    }
  }
  const qs = sp.toString()
  return qs ? `?${qs}` : ''
}

export const adminApi = {
  getDashboardSummary(accessToken: string): Promise<AdminDashboardSummary> {
    return requestAdminJson('/api/admin/dashboard/summary', accessToken, { method: 'GET' })
  },

  searchUsers(
    accessToken: string,
    params: { search?: string; role?: string; status?: string; page?: number; size?: number } = {},
  ): Promise<AdminPageResponse<AdminUserSummary>> {
    return requestAdminJson(`/api/admin/users${buildQuery(params)}`, accessToken, { method: 'GET' })
  },

  getUserDetail(accessToken: string, userId: string): Promise<AdminUserDetail> {
    return requestAdminJson(`/api/admin/users/${userId}`, accessToken, { method: 'GET' })
  },

  updateUserStatus(
    accessToken: string,
    userId: string,
    targetStatus: 'ACTIVE' | 'DISABLED',
    reason?: string,
  ): Promise<AdminUserDetail> {
    return requestAdminJson(`/api/admin/users/${userId}/status`, accessToken, {
      method: 'PATCH',
      body: JSON.stringify({ targetStatus, reason: reason?.trim() || undefined }),
    })
  },

  searchProviders(
    accessToken: string,
    params: {
      search?: string
      providerType?: string
      verificationStatus?: string
      page?: number
      size?: number
    } = {},
  ): Promise<AdminPageResponse<AdminProviderSummary>> {
    return requestAdminJson(`/api/admin/providers${buildQuery(params)}`, accessToken, {
      method: 'GET',
    })
  },

  getProviderDetail(accessToken: string, providerProfileId: string): Promise<AdminProviderDetail> {
    return requestAdminJson(`/api/admin/providers/${providerProfileId}`, accessToken, {
      method: 'GET',
    })
  },

  approveProvider(
    accessToken: string,
    providerProfileId: string,
    reason?: string,
  ): Promise<AdminProviderDetail> {
    return requestAdminJson(`/api/admin/providers/${providerProfileId}/approve`, accessToken, {
      method: 'POST',
      body: JSON.stringify({ reason: reason?.trim() || undefined }),
    })
  },

  rejectProvider(
    accessToken: string,
    providerProfileId: string,
    reason: string,
  ): Promise<AdminProviderDetail> {
    return requestAdminJson(`/api/admin/providers/${providerProfileId}/reject`, accessToken, {
      method: 'POST',
      body: JSON.stringify({ reason: reason.trim() }),
    })
  },

  searchListings(
    accessToken: string,
    params: {
      search?: string
      categoryId?: number
      status?: string
      page?: number
      size?: number
    } = {},
  ): Promise<AdminPageResponse<AdminListingSummary>> {
    return requestAdminJson(`/api/admin/listings${buildQuery(params)}`, accessToken, {
      method: 'GET',
    })
  },

  getListingDetail(accessToken: string, listingId: string): Promise<AdminListingDetail> {
    return requestAdminJson(`/api/admin/listings/${listingId}`, accessToken, { method: 'GET' })
  },

  deactivateListing(
    accessToken: string,
    listingId: string,
    reason: string,
  ): Promise<AdminListingDetail> {
    return requestAdminJson(`/api/admin/listings/${listingId}/deactivate`, accessToken, {
      method: 'POST',
      body: JSON.stringify({ reason: reason.trim() }),
    })
  },

  reactivateListing(
    accessToken: string,
    listingId: string,
    reason?: string,
  ): Promise<AdminListingDetail> {
    return requestAdminJson(`/api/admin/listings/${listingId}/reactivate`, accessToken, {
      method: 'POST',
      body: JSON.stringify({ reason: reason?.trim() || undefined }),
    })
  },

  searchReservations(
    accessToken: string,
    params: {
      search?: string
      status?: string
      fromDate?: string
      toDate?: string
      page?: number
      size?: number
    } = {},
  ): Promise<AdminPageResponse<AdminReservationSummary>> {
    return requestAdminJson(`/api/admin/reservations${buildQuery(params)}`, accessToken, {
      method: 'GET',
    })
  },

  getReservationDetail(accessToken: string, reservationId: string): Promise<ReservationDetail> {
    return requestAdminJson(`/api/admin/reservations/${reservationId}`, accessToken, {
      method: 'GET',
    })
  },

  searchPayments(
    accessToken: string,
    params: {
      search?: string
      status?: string
      paymentMethod?: string
      fromDate?: string
      toDate?: string
      page?: number
      size?: number
    } = {},
  ): Promise<AdminPageResponse<AdminPaymentSummary>> {
    return requestAdminJson(`/api/admin/payments${buildQuery(params)}`, accessToken, {
      method: 'GET',
    })
  },

  getPaymentDetail(accessToken: string, paymentId: string): Promise<PaymentTransaction> {
    return requestAdminJson(`/api/admin/payments/${paymentId}`, accessToken, { method: 'GET' })
  },

  searchAuditLogs(
    accessToken: string,
    params: {
      actionType?: string
      targetEntityType?: string
      fromDate?: string
      toDate?: string
      page?: number
      size?: number
    } = {},
  ): Promise<AdminPageResponse<AdminAuditLog>> {
    return requestAdminJson(`/api/admin/audit-logs${buildQuery(params)}`, accessToken, {
      method: 'GET',
    })
  },
}
