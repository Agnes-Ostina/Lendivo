import { getApiBaseUrl } from '../config/api'
import { ApiError, type ApiErrorPayload } from '../types/auth'
import type {
  ConfirmPhysicalPaymentInput,
  InitiatePaymentInput,
  InitiatePaymentResult,
  PaymentMethod,
  PaymentStatus,
  PaymentTransaction,
  ProviderPaymentSettings,
  ReservationPaymentSummary,
  UpdateProviderPaymentSettingsInput,
} from '../types/payment'

function friendlyPaymentError(status: number, code: string, fallback?: string): string {
  switch (code) {
    case 'PAYMENT_NOT_FOUND':
      return 'The requested payment transaction could not be found.'
    case 'RESERVATION_NOT_FOUND':
      return 'The requested reservation could not be found.'
    case 'PROVIDER_PROFILE_NOT_FOUND':
      return 'Complete your Shop Owner or Individual Lender profile before managing payment settings.'
    case 'PAYMENT_ACCESS_DENIED':
    case 'ACCESS_DENIED':
      return fallback ?? 'You do not have permission to perform this payment action.'
    case 'PAYMENT_CONFLICT':
      return fallback ?? 'This payment action is not allowed in the current reservation or transaction state.'
    case 'PAYMENT_GATEWAY_NOT_CONFIGURED':
      return (
        fallback ??
        'Online PayHere Sandbox checkout is not configured on the backend yet. Contact support or choose Pay at Shop if enabled.'
      )
    case 'TOKEN_EXPIRED':
      return 'Your session has expired. Please sign in again.'
    case 'INVALID_TOKEN':
    case 'AUTHENTICATION_REQUIRED':
      return 'Please sign in to continue.'
    case 'VALIDATION_ERROR':
      return fallback && fallback.trim().length > 0 && fallback !== 'Validation failed.'
        ? fallback
        : 'Please review the highlighted payment details and try again.'
    default:
      if (fallback && fallback.trim().length > 0) {
        return fallback
      }
      if (status >= 500) {
        return 'The Lendivo server encountered an unexpected issue. Please try again shortly.'
      }
      return 'Unable to complete the payment request. Please try again.'
  }
}

async function requestPaymentJson<T>(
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
      message: friendlyPaymentError(response.status, code, errorPayload.message),
      status: response.status,
      code,
      fieldErrors: errorPayload.fieldErrors,
    })
  }

  return payload as T
}

export async function getProviderPaymentSettings(
  accessToken: string,
  providerProfileId?: string,
): Promise<ProviderPaymentSettings> {
  const query = providerProfileId ? `?providerProfileId=${encodeURIComponent(providerProfileId)}` : ''
  return requestPaymentJson<ProviderPaymentSettings>(
    `/api/provider/payment-settings${query}`,
    accessToken,
    { method: 'GET' },
  )
}

export async function updateProviderPaymentSettings(
  accessToken: string,
  input: UpdateProviderPaymentSettingsInput,
): Promise<ProviderPaymentSettings> {
  return requestPaymentJson<ProviderPaymentSettings>('/api/provider/payment-settings', accessToken, {
    method: 'PUT',
    body: JSON.stringify(input),
  })
}

export async function getReservationPayments(
  accessToken: string,
  reservationId: string,
): Promise<ReservationPaymentSummary> {
  return requestPaymentJson<ReservationPaymentSummary>(
    `/api/reservations/${reservationId}/payments`,
    accessToken,
    { method: 'GET' },
  )
}

export async function initiatePayment(
  accessToken: string,
  input: InitiatePaymentInput,
): Promise<InitiatePaymentResult> {
  return requestPaymentJson<InitiatePaymentResult>('/api/payments/initiate', accessToken, {
    method: 'POST',
    body: JSON.stringify(input),
  })
}

export async function confirmPhysicalPayment(
  accessToken: string,
  input: ConfirmPhysicalPaymentInput,
): Promise<PaymentTransaction> {
  return requestPaymentJson<PaymentTransaction>('/api/payments/pay-at-shop/confirm', accessToken, {
    method: 'POST',
    body: JSON.stringify(input),
  })
}

export async function getPaymentTransaction(
  accessToken: string,
  paymentId: string,
): Promise<PaymentTransaction> {
  return requestPaymentJson<PaymentTransaction>(`/api/payments/${paymentId}`, accessToken, {
    method: 'GET',
  })
}

export async function listCustomerPaymentHistory(
  accessToken: string,
): Promise<PaymentTransaction[]> {
  return requestPaymentJson<PaymentTransaction[]>('/api/payments/customer/history', accessToken, {
    method: 'GET',
  })
}

export async function listProviderPaymentHistory(
  accessToken: string,
  filters?: { status?: PaymentStatus | 'ALL'; paymentMethod?: PaymentMethod | 'ALL' },
): Promise<PaymentTransaction[]> {
  const params = new URLSearchParams()
  if (filters?.status && filters.status !== 'ALL') {
    params.set('status', filters.status)
  }
  if (filters?.paymentMethod && filters.paymentMethod !== 'ALL') {
    params.set('paymentMethod', filters.paymentMethod)
  }
  const qs = params.toString() ? `?${params.toString()}` : ''
  return requestPaymentJson<PaymentTransaction[]>(
    `/api/payments/provider/history${qs}`,
    accessToken,
    { method: 'GET' },
  )
}
