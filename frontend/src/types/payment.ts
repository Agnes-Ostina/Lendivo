import type { SettlementStatus } from './pricing'
import type { ReservationStatus } from './reservation'

export type PaymentMethod = 'PAYHERE_ONLINE' | 'PAY_AT_SHOP'

export type PaymentPurpose =
  | 'ADVANCE_PAYMENT'
  | 'REMAINING_PICKUP'
  | 'ADDITIONAL_CHARGES'
  | 'FINAL_SETTLEMENT'

export type PaymentStatus = 'PENDING' | 'SUCCEEDED' | 'FAILED' | 'CANCELLED' | 'CHARGED_BACK'

export type PaymentAttemptStatus =
  | 'INITIATED'
  | 'PENDING'
  | 'SUCCEEDED'
  | 'FAILED'
  | 'CANCELLED'
  | 'CHARGED_BACK'

export type PaymentGatewayName = 'PAYHERE_SANDBOX' | 'PHYSICAL_SHOP'

export type CallbackProcessingStatus =
  | 'PROCESSED'
  | 'DUPLICATE_IGNORED'
  | 'REJECTED_INVALID_SIGNATURE'
  | 'REJECTED_INVALID_MERCHANT'
  | 'REJECTED_UNKNOWN_ORDER'
  | 'REJECTED_AMOUNT_MISMATCH'
  | 'REJECTED_CURRENCY_MISMATCH'
  | 'IGNORED_ALREADY_SUCCEEDED'
  | 'REJECTED_INVALID_PAYLOAD'

export interface ProviderPaymentSettings {
  providerProfileId: string
  providerDisplayName: string
  onlinePaymentEnabled: boolean
  payAtShopEnabled: boolean
  updatedAt: string
}

export interface UpdateProviderPaymentSettingsInput {
  providerProfileId?: string
  onlinePaymentEnabled: boolean
  payAtShopEnabled: boolean
}

export interface InitiatePaymentInput {
  reservationId: string
  paymentPurpose: PaymentPurpose
  paymentMethod: PaymentMethod
  currency?: string
}

export interface ConfirmPhysicalPaymentInput {
  transactionId: string
  confirmedAmount: number
  currency?: string
  receiptReference?: string
  notes?: string
}

export interface PayHereCheckoutData {
  checkoutUrl: string
  sandbox: boolean
  merchantId: string
  returnUrl: string
  cancelUrl: string
  notifyUrl: string
  orderId: string
  items: string
  currency: string
  amount: string
  firstName: string
  lastName: string
  email: string
  phone: string
  address: string
  city: string
  country: string
  hash: string
  custom1: string
  custom2: string
}

export interface PaymentAttempt {
  id: string
  attemptNumber: number
  gatewayReference: string | null
  attemptStatus: PaymentAttemptStatus
  gatewayStatusCode: string | null
  safeGatewayMessage: string | null
  initiatedAt: string
  completedAt: string | null
}

export interface PhysicalPaymentConfirmation {
  id: string
  transactionId: string
  reservationId: string
  paymentPurpose: PaymentPurpose
  confirmedAmount: number
  currency: string
  confirmedByUserId: string
  confirmedByName: string
  receiptReference: string | null
  notes: string | null
  confirmedAt: string
}

export interface PaymentGatewayCallback {
  id: string
  gatewayEventReference: string | null
  gatewayStatusCode: string | null
  reportedAmount: number | null
  reportedCurrency: string | null
  signatureValid: boolean
  processingStatus: CallbackProcessingStatus
  processingResult: string
  receivedAt: string
}

export interface PaymentTransaction {
  id: string
  reservationId: string
  reservationReference: string
  reservationStatus: ReservationStatus
  chargeBreakdownId: string | null
  settlementId: string | null
  customerId: string
  customerName: string
  providerProfileId: string
  providerDisplayName: string
  paymentMethod: PaymentMethod
  paymentPurpose: PaymentPurpose
  amount: number
  currency: string
  internalReference: string
  externalGatewayReference: string | null
  status: PaymentStatus
  gatewayName: PaymentGatewayName
  failureReason: string | null
  succeededAt: string | null
  createdAt: string
  updatedAt: string
  attempts: PaymentAttempt[]
  physicalConfirmation: PhysicalPaymentConfirmation | null
  callbacks: PaymentGatewayCallback[]
}

export interface InitiatePaymentResult {
  transaction: PaymentTransaction
  payHereCheckout: PayHereCheckoutData | null
}

export interface ReservationPaymentSummary {
  reservationId: string
  reservationReference: string
  reservationStatus: ReservationStatus
  currency: string
  onlinePaymentEnabled: boolean
  payAtShopEnabled: boolean
  rentalSubtotal: number
  refundableDeposit: number
  advanceAmountDue: number
  advancePaid: boolean
  remainingPickupAmount: number
  remainingPickupPaid: boolean
  additionalChargesAmount: number
  additionalChargesPaid: boolean
  settlementStatus: SettlementStatus | null
  finalAdditionalAmountDue: number
  finalSettlementPaid: boolean
  finalRefundableAmount: number
  totalVerifiedPaid: number
  transactions: PaymentTransaction[]
}

export const PAYMENT_PURPOSE_LABELS: Record<PaymentPurpose, string> = {
  ADVANCE_PAYMENT: 'Advance Payment',
  REMAINING_PICKUP: 'Remaining Pickup Payment',
  ADDITIONAL_CHARGES: 'Additional Charges',
  FINAL_SETTLEMENT: 'Final Settlement',
}

export const PAYMENT_METHOD_LABELS: Record<PaymentMethod, string> = {
  PAYHERE_ONLINE: 'PayHere Sandbox (Online)',
  PAY_AT_SHOP: 'Pay at Shop (Physical)',
}

export const PAYMENT_STATUS_LABELS: Record<PaymentStatus, string> = {
  PENDING: 'Pending Verification',
  SUCCEEDED: 'Succeeded',
  FAILED: 'Failed',
  CANCELLED: 'Cancelled',
  CHARGED_BACK: 'Charged Back',
}

export function paymentStatusPillClass(status: PaymentStatus): string {
  switch (status) {
    case 'SUCCEEDED':
      return 'status-pill status-approved'
    case 'PENDING':
      return 'status-pill status-pending'
    case 'FAILED':
    case 'CANCELLED':
    case 'CHARGED_BACK':
      return 'status-pill status-rejected'
  }
}
