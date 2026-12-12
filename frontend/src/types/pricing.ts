import type { RentalRateUnit } from './catalogue'

export type AdvancePaymentType = 'PERCENTAGE' | 'FIXED_AMOUNT'

export type LateFeeUnit = 'HOURLY' | 'DAILY'

export type SettlementStatus = 'DRAFT' | 'FINALIZED'

export type SettlementLineType = 'ADDITIONAL_CHARGE' | 'LATE_FEE' | 'DAMAGE_DEDUCTION'

export interface ProviderPricingRule {
  id: string
  providerProfileId: string
  providerDisplayName: string
  shopId: string | null
  shopName: string | null
  ruleName: string
  rentalRate: number
  rentalRateUnit: RentalRateUnit
  minRentalDuration: number
  advancePaymentType: AdvancePaymentType
  advancePaymentValue: number
  refundableDeposit: number
  lateFeeAmount: number
  lateFeeUnit: LateFeeUnit
  additionalChargeDescription: string | null
  additionalChargeAmount: number
  active: boolean
  effectiveFrom: string | null
  effectiveTo: string | null
  createdAt: string
  updatedAt: string
}

export interface SavePricingRuleInput {
  shopId?: string
  ruleName: string
  rentalRate: number
  rentalRateUnit: RentalRateUnit
  minRentalDuration: number
  advancePaymentType: AdvancePaymentType
  advancePaymentValue: number
  refundableDeposit: number
  lateFeeAmount: number
  lateFeeUnit: LateFeeUnit
  additionalChargeDescription?: string
  additionalChargeAmount: number
  effectiveFrom?: string
  effectiveTo?: string
}

export interface ReservationChargeBreakdown {
  id: string
  reservationId: string
  reservationReference: string
  pricingRuleId: string | null
  rentalDurationUnits: number
  rentalRateUnit: RentalRateUnit
  rentalSubtotal: number
  advancePaymentType: AdvancePaymentType
  advancePaymentValue: number
  advanceAmountDue: number
  remainingPickupAmount: number
  refundableDeposit: number
  additionalChargeDescription: string | null
  additionalChargesTotal: number
  lateFeeRateSnapshot: number
  lateFeeUnitSnapshot: LateFeeUnit
  totalEstimatedAmount: number
  createdAt: string
}

export interface SettlementLineItem {
  id: string
  lineType: SettlementLineType
  amount: number
  description: string
  rentalItemId: string | null
  rentalItemName: string | null
  inspectionId: string | null
  recordedByName: string
  recordedAt: string
}

export interface RentalSettlement {
  id: string
  reservationId: string
  reservationReference: string
  status: SettlementStatus
  agreedReturnAt: string
  actualReturnAt: string | null
  originalRentalAmount: number
  advanceAmount: number
  remainingPickupAmount: number
  refundableDeposit: number
  additionalChargesTotal: number
  lateFeesTotal: number
  damageDeductionsTotal: number
  totalDeductions: number
  totalPayableAmount: number
  amountAlreadyPaid: number
  remainingAmountDue: number
  depositDeductedAmount: number
  finalRefundableAmount: number
  finalAdditionalAmountDue: number
  calculatedByName: string
  finalizedByName: string | null
  finalizedAt: string | null
  lineItems: SettlementLineItem[]
  createdAt: string
  updatedAt: string
}

export const SETTLEMENT_LINE_TYPE_LABELS: Record<SettlementLineType, string> = {
  ADDITIONAL_CHARGE: 'Additional charge',
  LATE_FEE: 'Late return fee',
  DAMAGE_DEDUCTION: 'Damage deduction',
}

export const ADVANCE_PAYMENT_TYPE_LABELS: Record<AdvancePaymentType, string> = {
  PERCENTAGE: 'Percentage (%)',
  FIXED_AMOUNT: 'Fixed amount (LKR)',
}

export const LATE_FEE_UNIT_LABELS: Record<LateFeeUnit, string> = {
  HOURLY: 'Per late hour',
  DAILY: 'Per late day',
}
