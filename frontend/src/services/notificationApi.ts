import { getApiBaseUrl } from '../config/api'
import { ApiError, type ApiErrorPayload } from '../types/auth'
import type {
  MarkAllReadResponse,
  NotificationItem,
  NotificationPageResponse,
  UnreadNotificationCountResponse,
} from '../types/notification'

function friendlyNotificationError(status: number, code: string, fallback?: string): string {
  switch (code) {
    case 'NOTIFICATION_NOT_FOUND':
      return 'That notification could not be found.'
    case 'NOTIFICATION_ACCESS_DENIED':
    case 'ACCESS_DENIED':
      return 'You do not have permission to access this notification.'
    case 'TOKEN_EXPIRED':
      return 'Your session has expired. Please sign in again.'
    case 'INVALID_TOKEN':
    case 'AUTHENTICATION_REQUIRED':
      return 'Please sign in to view your notifications.'
    default:
      if (fallback && fallback.trim().length > 0) return fallback
      if (status >= 500) {
        return 'Unable to reach Lendivo notifications right now. Please try again.'
      }
      return 'Unable to complete the notification request. Please try again.'
  }
}

async function requestNotificationJson<T>(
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
      message: friendlyNotificationError(response.status, code, errorPayload.message),
      status: response.status,
      code,
      fieldErrors: errorPayload.fieldErrors,
    })
  }

  return payload as T
}

export const notificationApi = {
  listMyNotifications(
    accessToken: string,
    params: { unreadOnly?: boolean; page?: number; size?: number } = {},
  ): Promise<NotificationPageResponse> {
    const sp = new URLSearchParams()
    if (params.unreadOnly) sp.set('unreadOnly', 'true')
    if (params.page !== undefined) sp.set('page', String(params.page))
    if (params.size !== undefined) sp.set('size', String(params.size))
    const qs = sp.toString()
    return requestNotificationJson(`/api/notifications${qs ? `?${qs}` : ''}`, accessToken, {
      method: 'GET',
    })
  },

  getUnreadCount(accessToken: string): Promise<UnreadNotificationCountResponse> {
    return requestNotificationJson('/api/notifications/unread-count', accessToken, {
      method: 'GET',
    })
  },

  markAsRead(accessToken: string, notificationId: string): Promise<NotificationItem> {
    return requestNotificationJson(`/api/notifications/${notificationId}/read`, accessToken, {
      method: 'PATCH',
    })
  },

  markAllAsRead(accessToken: string): Promise<MarkAllReadResponse> {
    return requestNotificationJson('/api/notifications/read-all', accessToken, {
      method: 'PATCH',
    })
  },
}
