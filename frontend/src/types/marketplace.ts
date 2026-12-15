import type { RentalItemOwnerType, RentalRateUnit } from './catalogue'

export type MarketplaceSortOption = 'NEWEST' | 'PRICE_ASC' | 'PRICE_DESC'

export type MarketplaceProviderFilter = 'ALL' | 'SHOP' | 'INDIVIDUAL_LENDER'

export interface MarketplaceConditionSummary {
  hasConditionNotes: boolean
  preExistingDamage: string | null
  wearAndTear: string | null
  missingAccessories: string | null
  specialNotes: string | null
}

export interface MarketplaceProviderSummary {
  providerType: RentalItemOwnerType
  displayName: string
  city: string
  district: string
  locationLabel: string
  verified: boolean
}

export interface MarketplaceProviderDetail {
  providerType: RentalItemOwnerType
  displayName: string
  description: string | null
  city: string
  district: string
  locationLabel: string
  branchName: string | null
  operatingHours: string | null
  rentalTerms: string | null
  verified: boolean
}

export interface MarketplaceItemImage {
  id: string
  originalFilename: string
  sortOrder: number
  accessUrl: string
}

export interface MarketplaceItemCard {
  id: string
  name: string
  shortDescription: string
  categoryId: number
  categoryName: string
  rentalRate: number
  rentalRateUnit: RentalRateUnit
  refundableDeposit: number
  listedQuantity: number
  itemLocation: string
  primaryImageUrl: string | null
  imageCount: number
  provider: MarketplaceProviderSummary
  conditionSummary: MarketplaceConditionSummary
  createdAt: string
}

export interface MarketplaceItemDetail {
  id: string
  name: string
  description: string
  categoryId: number
  categoryName: string
  rentalRate: number
  rentalRateUnit: RentalRateUnit
  refundableDeposit: number
  listedQuantity: number
  availabilityNote: string
  itemLocation: string
  images: MarketplaceItemImage[]
  condition: MarketplaceConditionSummary
  provider: MarketplaceProviderDetail
  createdAt: string
  updatedAt: string
}

export interface MarketplacePageResponse<T> {
  items: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  hasNext: boolean
  hasPrevious: boolean
}

export interface MarketplaceSearchParams {
  q?: string
  categoryId?: number
  providerType?: MarketplaceProviderFilter
  location?: string
  minPrice?: number
  maxPrice?: number
  sort?: MarketplaceSortOption
  page?: number
  size?: number
}

export const MARKETPLACE_SORT_LABELS: Record<MarketplaceSortOption, string> = {
  NEWEST: 'Newest listings',
  PRICE_ASC: 'Price: Low to High',
  PRICE_DESC: 'Price: High to Low',
}

export const PROVIDER_FILTER_LABELS: Record<MarketplaceProviderFilter, string> = {
  ALL: 'All providers',
  SHOP: 'Rental Shops',
  INDIVIDUAL_LENDER: 'Individual Lenders',
}

export function providerTypeLabel(type: RentalItemOwnerType): string {
  return type === 'SHOP' ? 'Rental Shop' : 'Individual Lender'
}

export function buildShortConditionLabel(
  condition?: MarketplaceConditionSummary | null,
): string {
  if (!condition || !condition.hasConditionNotes) {
    return 'No pre-existing issues noted'
  }
  const parts: string[] = []
  if (condition.preExistingDamage) parts.push(`Damage: ${condition.preExistingDamage}`)
  if (condition.wearAndTear) parts.push(`Wear: ${condition.wearAndTear}`)
  if (condition.missingAccessories) parts.push(`Missing: ${condition.missingAccessories}`)
  if (parts.length === 0 && condition.specialNotes) parts.push(condition.specialNotes)
  return parts.join(' · ')
}
