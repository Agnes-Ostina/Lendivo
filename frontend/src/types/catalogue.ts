export type RentalItemOwnerType = 'SHOP' | 'INDIVIDUAL_LENDER'

export type RentalRateUnit = 'HOURLY' | 'DAILY' | 'WEEKLY'

export type ListingStatus = 'DRAFT' | 'PUBLISHED' | 'UNPUBLISHED' | 'DEACTIVATED'

export type ConditionRecordType = 'BASELINE' | 'PICKUP' | 'RETURN'

export interface ItemCategory {
  id: number
  name: string
  description: string | null
}

export interface ItemCondition {
  id: string
  recordType: ConditionRecordType
  preExistingDamage: string | null
  wearAndTear: string | null
  missingAccessories: string | null
  specialNotes: string | null
  updatedAt: string
}

export interface ItemConditionInput {
  preExistingDamage?: string
  wearAndTear?: string
  missingAccessories?: string
  specialNotes?: string
}

export interface RentalItemImage {
  id: string
  rentalItemId: string
  originalFilename: string
  contentType: string
  fileSize: number
  sortOrder: number
  accessUrl: string
  uploadedAt: string
}

export interface RentalItem {
  id: string
  ownerType: RentalItemOwnerType
  shopId: string | null
  shopName: string | null
  shopLocationId: string | null
  shopLocationName: string | null
  providerProfileId: string | null
  locationSummary: string | null
  categoryId: number
  categoryName: string
  name: string
  description: string
  rentalRate: number
  rentalRateUnit: RentalRateUnit
  refundableDeposit: number
  totalQuantity: number
  listingStatus: ListingStatus
  condition: ItemCondition | null
  images: RentalItemImage[]
  createdAt: string
  updatedAt: string
}

export interface CreateRentalItemRequest {
  ownerType: RentalItemOwnerType
  shopId?: string
  shopLocationId?: string
  categoryId: number
  name: string
  description: string
  rentalRate: number
  rentalRateUnit: RentalRateUnit
  refundableDeposit: number
  totalQuantity: number
  condition?: ItemConditionInput
}

export interface UpdateRentalItemRequest {
  shopLocationId?: string
  categoryId: number
  name: string
  description: string
  rentalRate: number
  rentalRateUnit: RentalRateUnit
  refundableDeposit: number
  totalQuantity: number
  condition?: ItemConditionInput
}

export const RENTAL_RATE_UNIT_LABELS: Record<RentalRateUnit, string> = {
  HOURLY: 'Per hour',
  DAILY: 'Per day',
  WEEKLY: 'Per week',
}

export const RENTAL_RATE_UNIT_SHORT: Record<RentalRateUnit, string> = {
  HOURLY: 'hr',
  DAILY: 'day',
  WEEKLY: 'wk',
}

export const LISTING_STATUS_LABELS: Record<ListingStatus, string> = {
  DRAFT: 'Draft',
  PUBLISHED: 'Published',
  UNPUBLISHED: 'Unpublished',
  DEACTIVATED: 'Deactivated (Admin)',
}

export const ALLOWED_IMAGE_MIME_TYPES = ['image/jpeg', 'image/png', 'image/webp'] as const

export const MAX_IMAGE_SIZE_BYTES = 5 * 1024 * 1024
export const MAX_IMAGES_PER_ITEM = 8

export function formatCurrency(amount: number): string {
  return `LKR ${amount.toLocaleString('en-LK', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`
}

export function validateImageFiles(files: File[], existingCount = 0): string | null {
  if (files.length === 0) {
    return 'Select at least one image file to upload.'
  }
  if (existingCount + files.length > MAX_IMAGES_PER_ITEM) {
    return `You can upload up to ${MAX_IMAGES_PER_ITEM} images per rental item.`
  }
  for (const file of files) {
    if (!ALLOWED_IMAGE_MIME_TYPES.includes(file.type as (typeof ALLOWED_IMAGE_MIME_TYPES)[number])) {
      return `"${file.name}" is not a supported format. Use JPEG, PNG, or WebP images.`
    }
    if (file.size === 0) {
      return `"${file.name}" is empty.`
    }
    if (file.size > MAX_IMAGE_SIZE_BYTES) {
      return `"${file.name}" exceeds the 5 MB image size limit.`
    }
  }
  return null
}
