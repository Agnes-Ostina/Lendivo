import type { RoleCode } from './auth'

export const NOTIFICATIONS_UPDATED_EVENT = 'lendivo:notifications-updated'

export function resolveSafeNotificationRoute(
  actionUrl: string | null,
  roles: readonly RoleCode[],
): string | null {
  if (!actionUrl || !actionUrl.startsWith('/')) {
    return null
  }
  if (actionUrl.startsWith('/dashboard/admin') || actionUrl.startsWith('/admin/')) {
    return roles.includes('ADMIN') ? actionUrl : null
  }
  if (actionUrl.startsWith('/provider/')) {
    const allowed =
      roles.includes('SHOP_OWNER') ||
      roles.includes('INDIVIDUAL_LENDER') ||
      roles.includes('RELOCATION_SELLER') ||
      roles.includes('ADMIN')
    return allowed ? actionUrl : null
  }
  if (actionUrl.startsWith('/shops')) {
    return roles.includes('SHOP_OWNER') || roles.includes('ADMIN') ? actionUrl : null
  }
  if (actionUrl.startsWith('/relocation/')) {
    return roles.includes('RELOCATION_SELLER') ? actionUrl : null
  }
  if (actionUrl === '/reservations') {
    return roles.includes('CUSTOMER') ? actionUrl : null
  }
  return actionUrl
}

export type NotificationType =
  | 'ACCOUNT_REGISTERED'
  | 'PROVIDER_PROFILE_SUBMITTED'
  | 'PROVIDER_APPROVED'
  | 'PROVIDER_REJECTED'
  | 'RESERVATION_CREATED'
  | 'RESERVATION_CANCELLED'
  | 'PAYMENT_PENDING'
  | 'PAYMENT_SUCCEEDED'
  | 'PAYMENT_FAILED'
  | 'PAY_AT_SHOP_CONFIRMED'
  | 'PICKUP_REMINDER'
  | 'RETURN_REMINDER'
  | 'INSPECTION_ACKNOWLEDGED'
  | 'SETTLEMENT_COMPLETED'
  | 'RELOCATION_INFO_REQUESTED'
  | 'RELOCATION_INFO_PROVIDED'
  | 'RELOCATION_OFFER_MADE'
  | 'RELOCATION_OFFER_ACCEPTED'
  | 'RELOCATION_OFFER_DECLINED'
  | 'RELOCATION_SHOP_ACCEPTED'
  | 'RELOCATION_REJECTED'
  | 'RELOCATION_COMPLETED'

export type NotificationEntityType =
  | 'USER'
  | 'PROVIDER_PROFILE'
  | 'RESERVATION'
  | 'PAYMENT_TRANSACTION'
  | 'CONDITION_INSPECTION'
  | 'RENTAL_SETTLEMENT'
  | 'RELOCATION_SUBMISSION'

export interface NotificationItem {
  id: string
  notificationType: NotificationType
  title: string
  message: string
  relatedEntityType: NotificationEntityType | null
  relatedEntityId: string | null
  actionUrl: string | null
  read: boolean
  readAt: string | null
  createdAt: string
}

export interface NotificationPageResponse {
  items: NotificationItem[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  hasNext: boolean
  hasPrevious: boolean
  unreadCount: number
}

export interface UnreadNotificationCountResponse {
  unreadCount: number
}

export interface MarkAllReadResponse {
  updatedCount: number
  unreadCount: number
}

export const NOTIFICATION_TYPE_LABELS: Record<NotificationType, string> = {
  ACCOUNT_REGISTERED: 'Account',
  PROVIDER_PROFILE_SUBMITTED: 'Provider Onboarding',
  PROVIDER_APPROVED: 'Provider Approved',
  PROVIDER_REJECTED: 'Provider Review',
  RESERVATION_CREATED: 'Reservation',
  RESERVATION_CANCELLED: 'Cancellation',
  PAYMENT_PENDING: 'Payment Pending',
  PAYMENT_SUCCEEDED: 'Payment Verified',
  PAYMENT_FAILED: 'Payment Failed',
  PAY_AT_SHOP_CONFIRMED: 'Pay at Shop',
  PICKUP_REMINDER: 'Pickup Reminder',
  RETURN_REMINDER: 'Return Reminder',
  INSPECTION_ACKNOWLEDGED: 'Inspection',
  SETTLEMENT_COMPLETED: 'Settlement',
  RELOCATION_INFO_REQUESTED: 'Relocation Info',
  RELOCATION_INFO_PROVIDED: 'Relocation Update',
  RELOCATION_OFFER_MADE: 'Relocation Offer',
  RELOCATION_OFFER_ACCEPTED: 'Offer Accepted',
  RELOCATION_OFFER_DECLINED: 'Offer Declined',
  RELOCATION_SHOP_ACCEPTED: 'Shop Accepted',
  RELOCATION_REJECTED: 'Relocation Update',
  RELOCATION_COMPLETED: 'Relocation Complete',
}
