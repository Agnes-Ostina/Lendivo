import { getApiBaseUrl } from '../config/api'
import { ApiError, type ApiErrorPayload } from '../types/auth'
import type {
  SaveShopLocationRequest,
  SaveShopRequest,
  Shop,
  ShopLocation,
} from '../types/shop'

function friendlyShopError(status: number, code: string, fallback?: string): string {
  switch (code) {
    case 'PROVIDER_NOT_APPROVED':
      return (
        fallback ??
        'Your Shop Owner profile must be approved by an administrator before managing rental shops.'
      )
    case 'SHOP_NOT_FOUND':
      return 'The requested rental shop could not be found.'
    case 'SHOP_LOCATION_NOT_FOUND':
      return 'The requested shop location could not be found.'
    case 'SHOP_ACCESS_DENIED':
    case 'ACCESS_DENIED':
      return 'You do not have permission to access or modify this shop.'
    case 'DUPLICATE_SHOP':
      return 'An active shop with this name already exists on your account.'
    case 'DUPLICATE_SHOP_LOCATION':
      return 'An active branch with this location name already exists for this shop.'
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

async function requestShopJson<T>(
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
      message: friendlyShopError(response.status, code, errorBody.message),
      status: response.status,
      code,
      fieldErrors: errorBody.fieldErrors ?? {},
    })
  }

  return payload as T
}

function cleanOptional(value?: string): string | undefined {
  if (!value) {
    return undefined
  }
  const trimmed = value.trim()
  return trimmed.length > 0 ? trimmed : undefined
}

function buildShopBody(request: SaveShopRequest): Record<string, string> {
  const body: Record<string, string> = {
    name: request.name.trim(),
    contactPhone: request.contactPhone.trim(),
  }
  const description = cleanOptional(request.description)
  if (description) {
    body.description = description
  }
  const contactEmail = cleanOptional(request.contactEmail)
  if (contactEmail) {
    body.contactEmail = contactEmail
  }
  const rentalTerms = cleanOptional(request.rentalTerms)
  if (rentalTerms) {
    body.rentalTerms = rentalTerms
  }
  return body
}

function buildLocationBody(request: SaveShopLocationRequest): Record<string, unknown> {
  const body: Record<string, unknown> = {
    locationName: request.locationName.trim(),
    addressLine: request.addressLine.trim(),
    city: request.city.trim(),
    district: request.district.trim(),
    operatingHours: request.operatingHours.trim(),
  }
  if (request.latitude !== undefined) {
    body.latitude = request.latitude
  }
  if (request.longitude !== undefined) {
    body.longitude = request.longitude
  }
  const contactPhone = cleanOptional(request.contactPhone)
  if (contactPhone) {
    body.contactPhone = contactPhone
  }
  if (request.primaryLocation !== undefined) {
    body.primaryLocation = request.primaryLocation
  }
  return body
}

export const shopApi = {
  listShops(accessToken: string): Promise<Shop[]> {
    return requestShopJson<Shop[]>('/api/shops', accessToken, { method: 'GET' })
  },

  getShop(accessToken: string, shopId: string): Promise<Shop> {
    return requestShopJson<Shop>(`/api/shops/${encodeURIComponent(shopId)}`, accessToken, {
      method: 'GET',
    })
  },

  createShop(accessToken: string, request: SaveShopRequest): Promise<Shop> {
    return requestShopJson<Shop>('/api/shops', accessToken, {
      method: 'POST',
      body: JSON.stringify(buildShopBody(request)),
    })
  },

  updateShop(accessToken: string, shopId: string, request: SaveShopRequest): Promise<Shop> {
    return requestShopJson<Shop>(`/api/shops/${encodeURIComponent(shopId)}`, accessToken, {
      method: 'PUT',
      body: JSON.stringify(buildShopBody(request)),
    })
  },

  deactivateShop(accessToken: string, shopId: string): Promise<Shop> {
    return requestShopJson<Shop>(
      `/api/shops/${encodeURIComponent(shopId)}/deactivate`,
      accessToken,
      { method: 'PATCH' },
    )
  },

  listLocations(accessToken: string, shopId: string): Promise<ShopLocation[]> {
    return requestShopJson<ShopLocation[]>(
      `/api/shops/${encodeURIComponent(shopId)}/locations`,
      accessToken,
      { method: 'GET' },
    )
  },

  addLocation(
    accessToken: string,
    shopId: string,
    request: SaveShopLocationRequest,
  ): Promise<ShopLocation> {
    return requestShopJson<ShopLocation>(
      `/api/shops/${encodeURIComponent(shopId)}/locations`,
      accessToken,
      {
        method: 'POST',
        body: JSON.stringify(buildLocationBody(request)),
      },
    )
  },

  updateLocation(
    accessToken: string,
    shopId: string,
    locationId: string,
    request: SaveShopLocationRequest,
  ): Promise<ShopLocation> {
    return requestShopJson<ShopLocation>(
      `/api/shops/${encodeURIComponent(shopId)}/locations/${encodeURIComponent(locationId)}`,
      accessToken,
      {
        method: 'PUT',
        body: JSON.stringify(buildLocationBody(request)),
      },
    )
  },

  deactivateLocation(
    accessToken: string,
    shopId: string,
    locationId: string,
  ): Promise<ShopLocation> {
    return requestShopJson<ShopLocation>(
      `/api/shops/${encodeURIComponent(shopId)}/locations/${encodeURIComponent(locationId)}/deactivate`,
      accessToken,
      { method: 'PATCH' },
    )
  },
}
