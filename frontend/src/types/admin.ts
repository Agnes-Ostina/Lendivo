import type { RoleCode } from './auth'
import type {
  ItemCondition,
  ListingStatus,
  RentalItemImage,
  RentalItemOwnerType,
  RentalRateUnit,
} from './catalogue'
import type { PaymentGatewayName, PaymentMethod, PaymentPurpose, PaymentStatus } from './payment'
import type { ProviderType, VerificationStatus } from './provider'
import type { ReservationStatus } from './reservation'

export type AdminActionType =
  | 'ACCOUNT_DISABLED'
  | 'ACCOUNT_REACTIVATED'
  | 'PROVIDER_APPROVED'
  | 'PROVIDER_REJECTED'
  | 'LISTING_DEACTIVATED'
  | 'LISTING_REACTIVATED'

export type AdminTargetEntityType = 'USER' | 'PROVIDER_PROFILE' | 'RENTAL_ITEM'

export interface AdminPageResponse<T> {
  items: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  hasNext: boolean
  hasPrevious: boolean
}

export interface AdminAuditLog {
  id: string
  adminUserId: string
  adminName: string
  adminEmail: string
  actionType: AdminActionType
  targetEntityType: AdminTargetEntityType
  targetEntityId: string
  previousStatus: string | null
  newStatus: string | null
  reason: string | null
  summary: string
  createdAt: string
}

export interface AdminDashboardSummary {
  totalUsers: number
  activeUsers: number
  disabledUsers: number
  usersByRole: Record<string, number>
  totalProviders: number
  pendingProviders: number
  approvedProviders: number
  rejectedProviders: number
  notRequiredProviders: number
  totalListings: number
  publishedListings: number
  draftListings: number
  unpublishedListings: number
  deactivatedListings: number
  totalReservations: number
  reservationsByStatus: Record<string, number>
  totalPaymentTransactions: number
  paymentsByStatus: Record<string, number>
  recentAuditLogs: AdminAuditLog[]
}

export interface AdminUserSummary {
  id: string
  fullName: string
  email: string
  phoneNumber: string | null
  accountStatus: string
  roles: RoleCode[]
  createdAt: string
  updatedAt: string
}

export interface AdminProviderSummary {
  id: string
  userId: string
  ownerFullName: string
  ownerEmail: string
  ownerAccountStatus: string
  providerType: ProviderType
  displayName: string
  city: string
  district: string
  verificationStatus: VerificationStatus
  reviewable: boolean
  createdAt: string
  updatedAt: string
}

export interface AdminUserDetail extends AdminUserSummary {
  reservationCount: number
  paymentTransactionCount: number
  providerProfiles: AdminProviderSummary[]
}

export interface AdminProviderDetail {
  id: string
  userId: string
  ownerFullName: string
  ownerEmail: string
  ownerAccountStatus: string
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
  requiresAdminReview: boolean
  reviewable: boolean
  verificationNote: string | null
  verifiedByUserId: string | null
  verifiedByName: string | null
  verifiedAt: string | null
  shopCount: number
  createdAt: string
  updatedAt: string
}

export interface AdminListingSummary {
  id: string
  name: string
  categoryId: number
  categoryName: string
  ownerType: RentalItemOwnerType
  shopId: string | null
  shopName: string | null
  providerProfileId: string
  providerDisplayName: string
  rentalRate: number
  rentalRateUnit: RentalRateUnit
  refundableDeposit: number
  totalQuantity: number
  listingStatus: ListingStatus
  moderationReason: string | null
  createdAt: string
  updatedAt: string
}

export interface AdminListingDetail extends AdminListingSummary {
  description: string
  ownerEmail: string
  moderatedByUserId: string | null
  moderatedByName: string | null
  moderatedAt: string | null
  condition: ItemCondition | null
  images: RentalItemImage[]
}

export interface AdminReservationSummary {
  id: string
  reservationReference: string
  status: ReservationStatus
  customerId: string
  customerName: string
  customerEmail: string
  providerUserId: string
  providerDisplayName: string
  providerType: RentalItemOwnerType
  shopName: string | null
  startDate: string
  endDate: string
  rentalDays: number
  totalRentalAmount: number
  totalDepositAmount: number
  createdAt: string
  updatedAt: string
}

export interface AdminPaymentSummary {
  id: string
  internalReference: string
  externalGatewayReference: string | null
  reservationId: string
  reservationReference: string
  customerId: string
  customerName: string
  providerDisplayName: string
  paymentMethod: PaymentMethod
  paymentPurpose: PaymentPurpose
  gatewayName: PaymentGatewayName
  amount: number
  currency: string
  status: PaymentStatus
  succeededAt: string | null
  createdAt: string
}

export const ADMIN_ACTION_LABELS: Record<AdminActionType, string> = {
  ACCOUNT_DISABLED: 'Account Disabled',
  ACCOUNT_REACTIVATED: 'Account Reactivated',
  PROVIDER_APPROVED: 'Provider Approved',
  PROVIDER_REJECTED: 'Provider Rejected',
  LISTING_DEACTIVATED: 'Listing Deactivated',
  LISTING_REACTIVATED: 'Listing Reactivated',
}
