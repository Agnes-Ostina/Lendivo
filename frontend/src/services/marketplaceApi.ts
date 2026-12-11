import { getApiBaseUrl } from '../config/api'
import { ApiError, type ApiErrorPayload } from '../types/auth'
import type { ItemCategory } from '../types/catalogue'
import type {
  MarketplaceItemCard,
  MarketplaceItemDetail,
  MarketplacePageResponse,
  MarketplaceSearchParams,
} from '../types/marketplace'

function friendlyMarketplaceError(status: number, code: string, fallback?: string): string {
  switch (code) {
    case 'MARKETPLACE_ITEM_NOT_FOUND':
      return 'This rental listing is no longer available or could not be found.'
    case 'VALIDATION_ERROR':
      return fallback && fallback.trim().length > 0 && fallback !== 'Validation failed.'
        ? fallback
        : 'Please review your search and filter values and try again.'
    default:
      if (fallback && fallback.trim().length > 0) {
        return fallback
      }
      if (status >= 500) {
        return 'The Lendivo marketplace is temporarily unavailable. Please try again shortly.'
      }
      return 'Unable to load marketplace listings. Please try again.'
  }
}

async function requestPublicJson<T>(path: string, signal?: AbortSignal): Promise<T> {
  const url = `${getApiBaseUrl()}${path}`
  let response: Response
  try {
    response = await fetch(url, {
      method: 'GET',
      headers: { Accept: 'application/json' },
      signal,
    })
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
      message: friendlyMarketplaceError(response.status, code, errorBody.message),
      status: response.status,
      code,
      fieldErrors: errorBody.fieldErrors ?? {},
    })
  }

  return payload as T
}

export const marketplaceApi = {
  listCategories(signal?: AbortSignal): Promise<ItemCategory[]> {
    return requestPublicJson<ItemCategory[]>('/api/marketplace/categories', signal)
  },

  searchItems(
    params: MarketplaceSearchParams,
    signal?: AbortSignal,
  ): Promise<MarketplacePageResponse<MarketplaceItemCard>> {
    const query = new URLSearchParams()
    if (params.q && params.q.trim().length > 0) {
      query.set('q', params.q.trim())
    }
    if (params.categoryId !== undefined) {
      query.set('categoryId', String(params.categoryId))
    }
    if (params.providerType && params.providerType !== 'ALL') {
      query.set('providerType', params.providerType)
    }
    if (params.location && params.location.trim().length > 0) {
      query.set('location', params.location.trim())
    }
    if (params.minPrice !== undefined) {
      query.set('minPrice', String(params.minPrice))
    }
    if (params.maxPrice !== undefined) {
      query.set('maxPrice', String(params.maxPrice))
    }
    if (params.sort) {
      query.set('sort', params.sort)
    }
    if (params.page !== undefined) {
      query.set('page', String(params.page))
    }
    if (params.size !== undefined) {
      query.set('size', String(params.size))
    }

    const qs = query.toString()
    return requestPublicJson<MarketplacePageResponse<MarketplaceItemCard>>(
      `/api/marketplace/items${qs ? `?${qs}` : ''}`,
      signal,
    )
  },

  getItemDetail(itemId: string, signal?: AbortSignal): Promise<MarketplaceItemDetail> {
    return requestPublicJson<MarketplaceItemDetail>(
      `/api/marketplace/items/${encodeURIComponent(itemId)}`,
      signal,
    )
  },
}
