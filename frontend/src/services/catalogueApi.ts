import { getApiBaseUrl } from '../config/api'
import { ApiError, type ApiErrorPayload } from '../types/auth'
import type {
  CreateRentalItemRequest,
  ItemCategory,
  ItemCondition,
  ItemConditionInput,
  RentalItem,
  RentalItemImage,
  UpdateRentalItemRequest,
} from '../types/catalogue'

function friendlyCatalogueError(status: number, code: string, fallback?: string): string {
  switch (code) {
    case 'PROVIDER_NOT_APPROVED':
      return (
        fallback ??
        'Your provider profile must be approved by an administrator before publishing rental items.'
      )
    case 'RENTAL_ITEM_NOT_FOUND':
      return 'The requested rental item could not be found.'
    case 'RENTAL_ITEM_IMAGE_NOT_FOUND':
      return 'The requested item image could not be found.'
    case 'INVALID_CATEGORY':
      return 'Please select a valid active item category.'
    case 'RENTAL_ITEM_ACCESS_DENIED':
    case 'ACCESS_DENIED':
      return 'You do not have permission to access or modify this rental item.'
    case 'FILE_TOO_LARGE':
      return 'The uploaded file exceeds the maximum allowed size of 5 MB.'
    case 'STORAGE_ERROR':
      return 'Image storage is temporarily unavailable. Please try again shortly.'
    case 'TOKEN_EXPIRED':
      return 'Your session has expired. Please sign in again.'
    case 'INVALID_TOKEN':
    case 'AUTHENTICATION_REQUIRED':
      return 'Your session is no longer valid. Please sign in to continue.'
    case 'VALIDATION_ERROR':
      return fallback && fallback.trim().length > 0 && fallback !== 'Validation failed.'
        ? fallback
        : 'Please review the highlighted fields and try again.'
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

async function requestCatalogue<T>(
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
    const errorBody = (payload && typeof payload === 'object' ? payload : {}) as ApiErrorPayload
    const code = errorBody.code ?? `HTTP_${response.status}`
    throw new ApiError({
      message: friendlyCatalogueError(response.status, code, errorBody.message),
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

function buildConditionBody(condition?: ItemConditionInput): Record<string, string> | undefined {
  if (!condition) {
    return undefined
  }
  const body: Record<string, string> = {}
  const damage = cleanOptional(condition.preExistingDamage)
  const wear = cleanOptional(condition.wearAndTear)
  const missing = cleanOptional(condition.missingAccessories)
  const notes = cleanOptional(condition.specialNotes)
  if (damage) body.preExistingDamage = damage
  if (wear) body.wearAndTear = wear
  if (missing) body.missingAccessories = missing
  if (notes) body.specialNotes = notes
  return Object.keys(body).length > 0 ? body : undefined
}

export const catalogueApi = {
  listCategories(accessToken: string): Promise<ItemCategory[]> {
    return requestCatalogue<ItemCategory[]>('/api/catalogue/categories', accessToken, {
      method: 'GET',
    })
  },

  listItems(accessToken: string): Promise<RentalItem[]> {
    return requestCatalogue<RentalItem[]>('/api/catalogue/items', accessToken, {
      method: 'GET',
    })
  },

  getItem(accessToken: string, itemId: string): Promise<RentalItem> {
    return requestCatalogue<RentalItem>(
      `/api/catalogue/items/${encodeURIComponent(itemId)}`,
      accessToken,
      { method: 'GET' },
    )
  },

  createItem(accessToken: string, request: CreateRentalItemRequest): Promise<RentalItem> {
    const body: Record<string, unknown> = {
      ownerType: request.ownerType,
      categoryId: request.categoryId,
      name: request.name.trim(),
      description: request.description.trim(),
      rentalRate: request.rentalRate,
      rentalRateUnit: request.rentalRateUnit,
      refundableDeposit: request.refundableDeposit,
      totalQuantity: request.totalQuantity,
    }
    if (request.shopId) {
      body.shopId = request.shopId
    }
    if (request.shopLocationId) {
      body.shopLocationId = request.shopLocationId
    }
    const condition = buildConditionBody(request.condition)
    if (condition) {
      body.condition = condition
    }
    return requestCatalogue<RentalItem>('/api/catalogue/items', accessToken, {
      method: 'POST',
      body: JSON.stringify(body),
    })
  },

  updateItem(
    accessToken: string,
    itemId: string,
    request: UpdateRentalItemRequest,
  ): Promise<RentalItem> {
    const body: Record<string, unknown> = {
      categoryId: request.categoryId,
      name: request.name.trim(),
      description: request.description.trim(),
      rentalRate: request.rentalRate,
      rentalRateUnit: request.rentalRateUnit,
      refundableDeposit: request.refundableDeposit,
      totalQuantity: request.totalQuantity,
    }
    if (request.shopLocationId) {
      body.shopLocationId = request.shopLocationId
    }
    const condition = buildConditionBody(request.condition)
    if (condition) {
      body.condition = condition
    }
    return requestCatalogue<RentalItem>(
      `/api/catalogue/items/${encodeURIComponent(itemId)}`,
      accessToken,
      {
        method: 'PUT',
        body: JSON.stringify(body),
      },
    )
  },

  updateCondition(
    accessToken: string,
    itemId: string,
    condition: ItemConditionInput,
  ): Promise<ItemCondition> {
    return requestCatalogue<ItemCondition>(
      `/api/catalogue/items/${encodeURIComponent(itemId)}/condition`,
      accessToken,
      {
        method: 'PUT',
        body: JSON.stringify({
          preExistingDamage: cleanOptional(condition.preExistingDamage) ?? null,
          wearAndTear: cleanOptional(condition.wearAndTear) ?? null,
          missingAccessories: cleanOptional(condition.missingAccessories) ?? null,
          specialNotes: cleanOptional(condition.specialNotes) ?? null,
        }),
      },
    )
  },

  publishItem(accessToken: string, itemId: string): Promise<RentalItem> {
    return requestCatalogue<RentalItem>(
      `/api/catalogue/items/${encodeURIComponent(itemId)}/publish`,
      accessToken,
      { method: 'PATCH' },
    )
  },

  unpublishItem(accessToken: string, itemId: string): Promise<RentalItem> {
    return requestCatalogue<RentalItem>(
      `/api/catalogue/items/${encodeURIComponent(itemId)}/unpublish`,
      accessToken,
      { method: 'PATCH' },
    )
  },

  listImages(accessToken: string, itemId: string): Promise<RentalItemImage[]> {
    return requestCatalogue<RentalItemImage[]>(
      `/api/catalogue/items/${encodeURIComponent(itemId)}/images`,
      accessToken,
      { method: 'GET' },
    )
  },

  uploadImages(accessToken: string, itemId: string, files: File[]): Promise<RentalItemImage[]> {
    const formData = new FormData()
    for (const file of files) {
      formData.append('files', file)
    }
    return requestCatalogue<RentalItemImage[]>(
      `/api/catalogue/items/${encodeURIComponent(itemId)}/images`,
      accessToken,
      {
        method: 'POST',
        body: formData,
      },
      true,
    )
  },

  deleteImage(accessToken: string, itemId: string, imageId: string): Promise<void> {
    return requestCatalogue<void>(
      `/api/catalogue/items/${encodeURIComponent(itemId)}/images/${encodeURIComponent(imageId)}`,
      accessToken,
      { method: 'DELETE' },
    )
  },
}
