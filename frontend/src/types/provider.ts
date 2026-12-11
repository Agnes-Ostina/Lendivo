import type { RoleCode } from './auth'

export type ProviderType = 'SHOP_OWNER' | 'INDIVIDUAL_LENDER' | 'RELOCATION_SELLER'

export type VerificationStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'NOT_REQUIRED'

export const PROVIDER_ROLE_CODES: readonly ProviderType[] = [
  'SHOP_OWNER',
  'INDIVIDUAL_LENDER',
  'RELOCATION_SELLER',
]

export interface ProviderProfile {
  id: string
  userId: string
  providerType: ProviderType
  displayName: string
  contactPersonName: string | null
  contactEmail: string
  contactPhone: string
  addressLine: string
  city: string
  district: string
  postalCode: string | null
  description: string | null
  nicNumber: string | null
  verificationStatus: VerificationStatus
  requiresVerification: boolean
  eligibleToPublishListings: boolean
  createdAt: string
  updatedAt: string
}

export interface ProviderOnboardingStatus {
  hasProfile: boolean
  profileId: string | null
  providerType: ProviderType
  verificationStatus: VerificationStatus | null
  requiresVerification: boolean
  eligibleToPublishListings: boolean
}

export interface CreateProviderProfileRequest {
  providerType: ProviderType
  displayName: string
  contactPersonName?: string
  contactEmail: string
  contactPhone: string
  addressLine: string
  city: string
  district: string
  postalCode?: string
  description?: string
  nicNumber?: string
}

export interface UpdateProviderProfileRequest {
  displayName: string
  contactPersonName?: string
  contactEmail: string
  contactPhone: string
  addressLine: string
  city: string
  district: string
  postalCode?: string
  description?: string
  nicNumber?: string
}

export interface ProviderFormValues {
  displayName: string
  contactPersonName: string
  contactEmail: string
  contactPhone: string
  addressLine: string
  city: string
  district: string
  postalCode: string
  description: string
  nicNumber: string
}

export function getProviderTypesForRoles(roles: readonly RoleCode[]): ProviderType[] {
  return PROVIDER_ROLE_CODES.filter((providerRole) => roles.includes(providerRole))
}

export function isProviderUser(roles: readonly RoleCode[]): boolean {
  return getProviderTypesForRoles(roles).length > 0
}
