import { getApiBaseUrl } from '../config/api'
import { ApiError, type ApiErrorPayload } from '../types/auth'
import type {
  ProviderPricingRule,
  RentalSettlement,
  ReservationChargeBreakdown,
  SavePricingRuleInput,
} from '../types/pricing'

function friendlyPricingError(status: number, code: string, fallback?: string): string {
  switch (code) {
    case 'PRICING_RULE_NOT_FOUND':
      return 'The requested pricing rule could not be found.'
    case 'SETTLEMENT_NOT_FOUND':
      return 'No final settlement has been calculated for this reservation yet.'
    case 'PRICING_ACCESS_DENIED':
    case 'ACCESS_DENIED':
      return fallback ?? 'You do not have permission to access or modify these financial records.'
    case 'SETTLEMENT_CONFLICT':
      return fallback ?? 'This settlement cannot be modified in its current state.'
    case 'TOKEN_EXPIRED':
      return 'Your session has expired. Please sign in again.'
    case 'INVALID_TOKEN':
    case 'AUTHENTICATION_REQUIRED':
      return 'Please sign in to continue.'
    case 'VALIDATION_ERROR':
      return fallback && fallback.trim().length > 0 && fallback !== 'Validation failed.'
        ? fallback
        : 'Please review the highlighted pricing fields and try again.'
    default:
      if (fallback && fallback.trim().length > 0) {
        return fallback
      }
      if (status >= 500) {
        return 'The Lendivo server encountered an unexpected issue. Please try again shortly.'
      }
      return 'Unable to complete the pricing request. Please try again.'
  }
}

async function requestPricingJson<T>(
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
      message: friendlyPricingError(response.status, code, errorBody.message),
      status: response.status,
      code,
      fieldErrors: errorBody.fieldErrors ?? {},
    })
  }

  return payload as T
}

function buildRuleBody(input: SavePricingRuleInput): Record<string, unknown> {
  const body: Record<string, unknown> = {
    ruleName: input.ruleName.trim(),
    rentalRate: input.rentalRate,
    rentalRateUnit: input.rentalRateUnit,
    minRentalDuration: input.minRentalDuration,
    advancePaymentType: input.advancePaymentType,
    advancePaymentValue: input.advancePaymentValue,
    refundableDeposit: input.refundableDeposit,
    lateFeeAmount: input.lateFeeAmount,
    lateFeeUnit: input.lateFeeUnit,
    additionalChargeAmount: input.additionalChargeAmount,
  }
  if (input.shopId) body.shopId = input.shopId
  if (input.additionalChargeDescription && input.additionalChargeDescription.trim().length > 0) {
    body.additionalChargeDescription = input.additionalChargeDescription.trim()
  }
  if (input.effectiveFrom) body.effectiveFrom = input.effectiveFrom
  if (input.effectiveTo) body.effectiveTo = input.effectiveTo
  return body
}

export const pricingApi = {
  listPricingRules(accessToken: string): Promise<ProviderPricingRule[]> {
    return requestPricingJson<ProviderPricingRule[]>('/api/provider/pricing-rules', accessToken, {
      method: 'GET',
    })
  },

  createPricingRule(
    accessToken: string,
    input: SavePricingRuleInput,
  ): Promise<ProviderPricingRule> {
    return requestPricingJson<ProviderPricingRule>('/api/provider/pricing-rules', accessToken, {
      method: 'POST',
      body: JSON.stringify(buildRuleBody(input)),
    })
  },

  updatePricingRule(
    accessToken: string,
    ruleId: string,
    input: SavePricingRuleInput,
  ): Promise<ProviderPricingRule> {
    return requestPricingJson<ProviderPricingRule>(
      `/api/provider/pricing-rules/${encodeURIComponent(ruleId)}`,
      accessToken,
      {
        method: 'PUT',
        body: JSON.stringify(buildRuleBody(input)),
      },
    )
  },

  togglePricingRuleStatus(
    accessToken: string,
    ruleId: string,
    active: boolean,
  ): Promise<ProviderPricingRule> {
    return requestPricingJson<ProviderPricingRule>(
      `/api/provider/pricing-rules/${encodeURIComponent(ruleId)}/status`,
      accessToken,
      {
        method: 'PATCH',
        body: JSON.stringify({ active }),
      },
    )
  },

  getChargeBreakdown(
    accessToken: string,
    reservationId: string,
  ): Promise<ReservationChargeBreakdown> {
    return requestPricingJson<ReservationChargeBreakdown>(
      `/api/reservations/${encodeURIComponent(reservationId)}/charge-breakdown`,
      accessToken,
      { method: 'GET' },
    )
  },

  getSettlement(accessToken: string, reservationId: string): Promise<RentalSettlement> {
    return requestPricingJson<RentalSettlement>(
      `/api/reservations/${encodeURIComponent(reservationId)}/settlement`,
      accessToken,
      { method: 'GET' },
    )
  },

  calculateSettlement(
    accessToken: string,
    reservationId: string,
    params: { actualReturnAt?: string; finalizeSettlement?: boolean } = {},
  ): Promise<RentalSettlement> {
    return requestPricingJson<RentalSettlement>(
      `/api/reservations/${encodeURIComponent(reservationId)}/settlement/calculate`,
      accessToken,
      {
        method: 'POST',
        body: JSON.stringify({
          actualReturnAt: params.actualReturnAt || undefined,
          finalizeSettlement: params.finalizeSettlement ?? false,
        }),
      },
    )
  },

  recordDamageDeduction(
    accessToken: string,
    reservationId: string,
    input: {
      rentalItemId?: string
      inspectionId?: string
      amount: number
      reason: string
    },
  ): Promise<RentalSettlement> {
    return requestPricingJson<RentalSettlement>(
      `/api/reservations/${encodeURIComponent(reservationId)}/settlement/damage-deductions`,
      accessToken,
      {
        method: 'POST',
        body: JSON.stringify({
          rentalItemId: input.rentalItemId || undefined,
          inspectionId: input.inspectionId || undefined,
          amount: input.amount,
          reason: input.reason.trim(),
        }),
      },
    )
  },
}
