import type { RentalItemOwnerType, RentalRateUnit } from './catalogue'

export type ReservationStatus =
  | 'RESERVED'
  | 'ADVANCE_PAID'
  | 'RENTED'
  | 'RETURNED'
  | 'QUALITY_TEST'
  | 'FINAL_SETTLEMENT'
  | 'CANCELLED'

export interface ItemAvailability {
  itemId: string
  startDate: string
  endDate: string
  rentalDays: number
  totalQuantity: number
  reservedQuantity: number
  availableQuantity: number
  requestedQuantity: number
  available: boolean
  unitRentalRate: number
  rentalRateUnit: RentalRateUnit
  depositPerUnit: number
  estimatedRentalAmount: number
  estimatedDepositAmount: number
  estimatedTotalAmount: number
  advanceAmountDue?: number
  remainingPickupAmount?: number
  additionalChargeDescription?: string | null
  additionalChargesTotal?: number
  lateFeeAmount?: number
  lateFeeUnit?: 'HOURLY' | 'DAILY'
}

export interface CreateReservationRequest {
  items: Array<{
    rentalItemId: string
    quantity: number
  }>
  startDate: string
  endDate: string
  notes?: string
}

export interface ReservationLineItem {
  id: string
  rentalItemId: string
  itemName: string
  quantity: number
  unitRentalRate: number
  rentalRateUnit: RentalRateUnit
  depositPerUnit: number
  lineRentalTotal: number
  lineDepositTotal: number
}

export interface ReservationStatusHistoryEntry {
  id: string
  previousStatus: ReservationStatus | null
  newStatus: ReservationStatus
  changedByName: string
  note: string | null
  changedAt: string
}

export interface ReservationSummary {
  id: string
  reservationReference: string
  status: ReservationStatus
  nextOperationalStatus: ReservationStatus | null
  cancellable: boolean
  startDate: string
  endDate: string
  rentalDays: number
  totalRentalAmount: number
  totalDepositAmount: number
  grandTotalAmount: number
  providerType: RentalItemOwnerType
  providerDisplayName: string
  customerName: string
  items: ReservationLineItem[]
  createdAt: string
  updatedAt: string
}

export interface ReservationDetail {
  id: string
  reservationReference: string
  status: ReservationStatus
  nextOperationalStatus: ReservationStatus | null
  cancellable: boolean
  startDate: string
  endDate: string
  rentalDays: number
  totalRentalAmount: number
  totalDepositAmount: number
  grandTotalAmount: number
  notes: string | null
  providerType: RentalItemOwnerType
  providerDisplayName: string
  customerName: string
  customerPhone: string | null
  cancelledAt: string | null
  cancellationReason: string | null
  items: ReservationLineItem[]
  statusHistory: ReservationStatusHistoryEntry[]
  createdAt: string
  updatedAt: string
}

export interface ReservationPageResponse<T> {
  items: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  hasNext: boolean
  hasPrevious: boolean
}

export const RESERVATION_STATUS_LABELS: Record<ReservationStatus, string> = {
  RESERVED: 'Reserved',
  ADVANCE_PAID: 'Advance Paid',
  RENTED: 'Rented',
  RETURNED: 'Returned',
  QUALITY_TEST: 'Quality Test',
  FINAL_SETTLEMENT: 'Final Settlement',
  CANCELLED: 'Cancelled',
}

export const NEXT_TRANSITION_ACTION_LABELS: Partial<Record<ReservationStatus, string>> = {
  ADVANCE_PAID: 'Confirm advance payment',
  RENTED: 'Mark as rented (handover)',
  RETURNED: 'Mark as returned',
  QUALITY_TEST: 'Start quality test',
  FINAL_SETTLEMENT: 'Complete final settlement',
}

export const RESERVATION_STATUS_FILTER_OPTIONS: Array<{
  value: 'ALL' | ReservationStatus
  label: string
}> = [
  { value: 'ALL', label: 'All statuses' },
  { value: 'RESERVED', label: 'Reserved' },
  { value: 'ADVANCE_PAID', label: 'Advance Paid' },
  { value: 'RENTED', label: 'Rented' },
  { value: 'RETURNED', label: 'Returned' },
  { value: 'QUALITY_TEST', label: 'Quality Test' },
  { value: 'FINAL_SETTLEMENT', label: 'Final Settlement' },
  { value: 'CANCELLED', label: 'Cancelled' },
]

export function reservationStatusPillClass(status: ReservationStatus): string {
  switch (status) {
    case 'FINAL_SETTLEMENT':
    case 'ADVANCE_PAID':
      return 'status-pill status-pill-approved'
    case 'CANCELLED':
      return 'status-pill status-pill-rejected'
    default:
      return 'status-pill status-pill-pending'
  }
}

export function getTodayIsoDate(): string {
  const now = new Date()
  const year = now.getFullYear()
  const month = String(now.getMonth() + 1).padStart(2, '0')
  const day = String(now.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

export function addDaysIsoDate(baseIso: string, days: number): string {
  const [y, m, d] = baseIso.split('-').map(Number)
  const date = new Date(Date.UTC(y, m - 1, d + days))
  const year = date.getUTCFullYear()
  const month = String(date.getUTCMonth() + 1).padStart(2, '0')
  const day = String(date.getUTCDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}
