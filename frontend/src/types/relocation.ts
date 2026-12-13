import type { RentalItem, RentalRateUnit } from './catalogue'

export type RelocationItemCondition = 'NEW' | 'LIKE_NEW' | 'GOOD' | 'FAIR' | 'POOR'

export type PreferredContactMethod = 'PHONE' | 'WHATSAPP' | 'EMAIL'

export type RelocationSubmissionStatus =
  | 'SUBMITTED'
  | 'UNDER_REVIEW'
  | 'MORE_INFORMATION_REQUIRED'
  | 'INFORMATION_PROVIDED'
  | 'OFFER_MADE'
  | 'OFFER_ACCEPTED'
  | 'OFFER_DECLINED'
  | 'SHOP_ACCEPTED'
  | 'REJECTED'
  | 'WITHDRAWN'
  | 'COMPLETED'

export type RelocationOfferStatus = 'PENDING' | 'ACCEPTED' | 'DECLINED' | 'EXPIRED' | 'WITHDRAWN'

export type RelocationDecisionType =
  | 'START_REVIEW'
  | 'REQUEST_MORE_INFO'
  | 'MAKE_OFFER'
  | 'SHOP_ACCEPT'
  | 'REJECT'
  | 'CONVERT_TO_INVENTORY'

export interface ParticipatingShop {
  shopId: string
  shopName: string
  description: string | null
  city: string
  district: string
  contactPhone: string
}

export interface RelocationSubmissionImage {
  id: string
  originalFilename: string
  contentType: string
  fileSizeBytes: number
  sortOrder: number
  accessUrl: string
  uploadedAt: string
}

export interface RelocationOffer {
  id: string
  shopId: string
  shopName: string
  offeredByUserId: string
  offeredByName: string
  offerAmount: number
  currency: string
  offerNotes: string | null
  status: RelocationOfferStatus
  expiresAt: string | null
  respondedByUserId: string | null
  respondedByName: string | null
  responseNote: string | null
  respondedAt: string | null
  createdAt: string
}

export interface RelocationReviewDecision {
  id: string
  shopId: string
  shopName: string
  decisionType: RelocationDecisionType
  decidedByUserId: string
  decidedByName: string
  reason: string | null
  offerAmount: number | null
  decidedAt: string
}

export interface RelocationStatusHistory {
  id: string
  previousStatus: RelocationSubmissionStatus | null
  newStatus: RelocationSubmissionStatus
  changedByUserId: string
  changedByName: string
  note: string | null
  changedAt: string
}

export interface RelocationSubmissionSummary {
  id: string
  submissionReference: string
  assignedShopId: string
  assignedShopName: string
  categoryId: number
  categoryName: string
  itemTitle: string
  itemCondition: RelocationItemCondition
  expectedSellingPrice: number | null
  currency: string
  collectionCity: string
  sellerName: string
  status: RelocationSubmissionStatus
  imageCount: number
  convertedRentalItemId: string | null
  createdAt: string
  updatedAt: string
}

export interface RelocationSubmissionDetail {
  id: string
  submissionReference: string
  sellerUserId: string
  sellerName: string
  assignedShopId: string
  assignedShopName: string
  categoryId: number
  categoryName: string
  itemTitle: string
  itemDescription: string
  brandOrModel: string | null
  itemCondition: RelocationItemCondition
  existingDefects: string | null
  conditionNotes: string | null
  expectedSellingPrice: number | null
  currency: string
  contactName: string
  contactPhone: string
  preferredContactMethod: PreferredContactMethod
  collectionAddress: string
  collectionCity: string
  collectionInstructions: string | null
  additionalNotes: string | null
  latestInfoRequest: string | null
  latestSellerResponse: string | null
  status: RelocationSubmissionStatus
  sellerEditable: boolean
  withdrawable: boolean
  convertibleToInventory: boolean
  convertedRentalItemId: string | null
  convertedRentalItemName: string | null
  convertedByUserId: string | null
  convertedByName: string | null
  convertedAt: string | null
  createdAt: string
  updatedAt: string
  images: RelocationSubmissionImage[]
  offers: RelocationOffer[]
  decisions: RelocationReviewDecision[]
  statusHistory: RelocationStatusHistory[]
}

export interface CreateRelocationSubmissionInput {
  assignedShopId: string
  categoryId: number
  itemTitle: string
  itemDescription: string
  brandOrModel?: string
  itemCondition: RelocationItemCondition
  existingDefects?: string
  conditionNotes?: string
  expectedSellingPrice?: number
  contactName: string
  contactPhone: string
  preferredContactMethod: PreferredContactMethod
  collectionAddress: string
  collectionCity: string
  collectionInstructions?: string
  additionalNotes?: string
}

export interface CreateRelocationOfferInput {
  offerAmount: number
  offerNotes?: string
  expiresAt?: string
}

export interface ConvertToInventoryInput {
  shopLocationId?: string
  itemName?: string
  itemDescription?: string
  rentalRate: number
  rentalRateUnit: RentalRateUnit
  refundableDeposit: number
  totalQuantity: number
  conversionNote?: string
}

export interface InventoryConversionResult {
  submission: RelocationSubmissionDetail
  createdRentalItem: RentalItem
}

export const RELOCATION_CONDITION_LABELS: Record<RelocationItemCondition, string> = {
  NEW: 'New (Unused)',
  LIKE_NEW: 'Like New',
  GOOD: 'Good',
  FAIR: 'Fair',
  POOR: 'Poor / Needs Repair',
}

export const CONTACT_METHOD_LABELS: Record<PreferredContactMethod, string> = {
  PHONE: 'Phone Call',
  WHATSAPP: 'WhatsApp',
  EMAIL: 'Email',
}

export const RELOCATION_STATUS_LABELS: Record<RelocationSubmissionStatus, string> = {
  SUBMITTED: 'Submitted',
  UNDER_REVIEW: 'Under Review',
  MORE_INFORMATION_REQUIRED: 'More Info Required',
  INFORMATION_PROVIDED: 'Info Provided',
  OFFER_MADE: 'Offer Made',
  OFFER_ACCEPTED: 'Offer Accepted',
  OFFER_DECLINED: 'Offer Declined',
  SHOP_ACCEPTED: 'Shop Accepted',
  REJECTED: 'Rejected',
  WITHDRAWN: 'Withdrawn',
  COMPLETED: 'Completed',
}

export const RELOCATION_DECISION_LABELS: Record<RelocationDecisionType, string> = {
  START_REVIEW: 'Started Review',
  REQUEST_MORE_INFO: 'Requested More Info',
  MAKE_OFFER: 'Made Offer',
  SHOP_ACCEPT: 'Confirmed Shop Acceptance',
  REJECT: 'Rejected Submission',
  CONVERT_TO_INVENTORY: 'Converted to Draft Inventory',
}

export function relocationStatusPillClass(status: RelocationSubmissionStatus): string {
  switch (status) {
    case 'SHOP_ACCEPTED':
    case 'OFFER_ACCEPTED':
    case 'COMPLETED':
      return 'status-pill status-approved'
    case 'REJECTED':
    case 'WITHDRAWN':
    case 'OFFER_DECLINED':
      return 'status-pill status-rejected'
    default:
      return 'status-pill status-pending'
  }
}
