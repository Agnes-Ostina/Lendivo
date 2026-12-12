import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useNavigate } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import { AuthProvider } from '../context/AuthProvider'
import type { AuthResponse, RoleCode } from '../types/auth'
import type { MarketplaceItemDetail } from '../types/marketplace'
import type {
  ProviderPricingRule,
  RentalSettlement,
  ReservationChargeBreakdown,
} from '../types/pricing'
import {
  addDaysIsoDate,
  getTodayIsoDate,
  type ItemAvailability,
  type ReservationDetail,
} from '../types/reservation'

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function buildLoginResponse(roles: RoleCode[]): AuthResponse {
  return {
    accessToken: 'eyJ.pricing.jwt.token',
    tokenType: 'Bearer',
    expiresInSeconds: 3600,
    user: {
      id: '77777777-7777-7777-7777-777777777777',
      fullName: roles.includes('CUSTOMER') ? 'Dinithi Perera' : 'Studio Manager',
      email: 'user@example.com',
      phoneNumber: '+94771234567',
      accountStatus: 'ACTIVE',
      roles,
      createdAt: '2026-12-12T10:00:00Z',
      updatedAt: '2026-12-12T10:00:00Z',
    },
  }
}

function buildPricingRule(overrides: Partial<ProviderPricingRule> = {}): ProviderPricingRule {
  return {
    id: 'rrrrrrrr-rrrr-rrrr-rrrr-rrrrrrrrrrrr',
    providerProfileId: '88888888-8888-8888-8888-888888888888',
    providerDisplayName: 'Colombo Audio House',
    shopId: null,
    shopName: null,
    ruleName: 'Standard Studio Rule',
    rentalRate: 5000,
    rentalRateUnit: 'DAILY',
    minRentalDuration: 1,
    advancePaymentType: 'PERCENTAGE',
    advancePaymentValue: 30,
    refundableDeposit: 10000,
    lateFeeAmount: 1500,
    lateFeeUnit: 'DAILY',
    additionalChargeDescription: 'Cleaning & calibration fee',
    additionalChargeAmount: 500,
    active: true,
    effectiveFrom: null,
    effectiveTo: null,
    createdAt: '2026-12-12T10:00:00Z',
    updatedAt: '2026-12-12T10:00:00Z',
    ...overrides,
  }
}

function buildItemDetail(): MarketplaceItemDetail {
  return {
    id: '11111111-1111-1111-1111-111111111111',
    name: 'Rode Boom Mic Kit',
    description: 'Studio microphone kit.',
    categoryId: 1,
    categoryName: 'Audio & Lighting',
    rentalRate: 5000,
    rentalRateUnit: 'DAILY',
    refundableDeposit: 10000,
    listedQuantity: 2,
    availabilityNote: 'Check dates.',
    itemLocation: 'Colombo',
    images: [],
    condition: {
      hasConditionNotes: false,
      preExistingDamage: null,
      wearAndTear: null,
      missingAccessories: null,
      specialNotes: null,
    },
    provider: {
      providerType: 'SHOP',
      displayName: 'Colombo Audio House',
      description: 'Pro audio.',
      city: 'Colombo',
      district: 'Colombo',
      locationLabel: 'Colombo',
      branchName: null,
      operatingHours: null,
      rentalTerms: null,
      verified: true,
    },
    createdAt: '2026-12-12T10:00:00Z',
    updatedAt: '2026-12-12T10:00:00Z',
  }
}

function buildAvailabilityWithBreakdown(): ItemAvailability {
  const today = getTodayIsoDate()
  return {
    itemId: '11111111-1111-1111-1111-111111111111',
    startDate: addDaysIsoDate(today, 2),
    endDate: addDaysIsoDate(today, 5),
    rentalDays: 3,
    totalQuantity: 2,
    reservedQuantity: 0,
    availableQuantity: 2,
    requestedQuantity: 1,
    available: true,
    unitRentalRate: 5000,
    rentalRateUnit: 'DAILY',
    depositPerUnit: 10000,
    estimatedRentalAmount: 15000,
    estimatedDepositAmount: 10000,
    estimatedTotalAmount: 25500,
    advanceAmountDue: 4500,
    remainingPickupAmount: 10500,
    additionalChargeDescription: 'Cleaning & calibration fee',
    additionalChargesTotal: 500,
    lateFeeAmount: 1500,
    lateFeeUnit: 'DAILY',
  }
}

function buildReservation(): ReservationDetail {
  return {
    id: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
    reservationReference: 'LND-20261212-SET00001',
    status: 'RETURNED',
    nextOperationalStatus: 'QUALITY_TEST',
    cancellable: false,
    startDate: '2027-01-10',
    endDate: '2027-01-13',
    rentalDays: 3,
    totalRentalAmount: 15000,
    totalDepositAmount: 10000,
    grandTotalAmount: 25000,
    notes: null,
    providerType: 'SHOP',
    providerDisplayName: 'Colombo Audio House',
    customerName: 'Dinithi Perera',
    customerPhone: '+94771234567',
    cancelledAt: null,
    cancellationReason: null,
    items: [
      {
        id: 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
        rentalItemId: '11111111-1111-1111-1111-111111111111',
        itemName: 'Rode Boom Mic Kit',
        quantity: 1,
        unitRentalRate: 5000,
        rentalRateUnit: 'DAILY',
        depositPerUnit: 10000,
        lineRentalTotal: 15000,
        lineDepositTotal: 10000,
      },
    ],
    statusHistory: [],
    createdAt: '2026-12-12T10:00:00Z',
    updatedAt: '2026-12-12T10:00:00Z',
  }
}

function buildBreakdown(): ReservationChargeBreakdown {
  return {
    id: 'cccccccc-cccc-cccc-cccc-cccccccccccc',
    reservationId: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
    reservationReference: 'LND-20261212-SET00001',
    pricingRuleId: 'rrrrrrrr-rrrr-rrrr-rrrr-rrrrrrrrrrrr',
    rentalDurationUnits: 3,
    rentalRateUnit: 'DAILY',
    rentalSubtotal: 15000,
    advancePaymentType: 'PERCENTAGE',
    advancePaymentValue: 30,
    advanceAmountDue: 4500,
    remainingPickupAmount: 10500,
    refundableDeposit: 10000,
    additionalChargeDescription: 'Cleaning & calibration fee',
    additionalChargesTotal: 500,
    lateFeeRateSnapshot: 1500,
    lateFeeUnitSnapshot: 'DAILY',
    totalEstimatedAmount: 25500,
    createdAt: '2026-12-12T10:00:00Z',
  }
}

function buildSettlement(overrides: Partial<RentalSettlement> = {}): RentalSettlement {
  return {
    id: 'dddddddd-dddd-dddd-dddd-dddddddddddd',
    reservationId: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
    reservationReference: 'LND-20261212-SET00001',
    status: 'DRAFT',
    agreedReturnAt: '2027-01-13T00:00:00Z',
    actualReturnAt: '2027-01-15T02:00:00Z',
    originalRentalAmount: 15000,
    advanceAmount: 4500,
    remainingPickupAmount: 10500,
    refundableDeposit: 10000,
    additionalChargesTotal: 500,
    lateFeesTotal: 3000,
    damageDeductionsTotal: 0,
    totalDeductions: 3000,
    totalPayableAmount: 18500,
    amountAlreadyPaid: 15500,
    remainingAmountDue: 0,
    depositDeductedAmount: 3000,
    finalRefundableAmount: 7000,
    finalAdditionalAmountDue: 0,
    calculatedByName: 'Studio Manager',
    finalizedByName: null,
    finalizedAt: null,
    lineItems: [
      {
        id: 'line-1',
        lineType: 'ADDITIONAL_CHARGE',
        amount: 500,
        description: 'Cleaning & calibration fee',
        rentalItemId: null,
        rentalItemName: null,
        inspectionId: null,
        recordedByName: 'Studio Manager',
        recordedAt: '2026-12-12T11:00:00Z',
      },
      {
        id: 'line-2',
        lineType: 'LATE_FEE',
        amount: 3000,
        description: 'Late return fee (2 daily period(s) past agreed return)',
        rentalItemId: null,
        rentalItemName: null,
        inspectionId: null,
        recordedByName: 'Studio Manager',
        recordedAt: '2026-12-12T11:00:01Z',
      },
    ],
    createdAt: '2026-12-12T11:00:00Z',
    updatedAt: '2026-12-12T11:00:00Z',
    ...overrides,
  }
}

function NavHelper({ target }: { target: string }) {
  const navigate = useNavigate()
  return (
    <button type="button" onClick={() => navigate(target)}>
      GoToTarget
    </button>
  )
}

function renderApp(initialEntries: string[], navTarget?: string) {
  return render(
    <MemoryRouter initialEntries={initialEntries}>
      <AuthProvider>
        <App />
        {navTarget && <NavHelper target={navTarget} />}
      </AuthProvider>
    </MemoryRouter>,
  )
}

async function signIn(user: ReturnType<typeof userEvent.setup>) {
  await user.type(screen.getByLabelText(/Email address/i), 'user@example.com')
  await user.type(screen.getByLabelText(/^Password$/i), 'StrongPass123!')
  await user.click(screen.getByRole('button', { name: /^Sign in$/i }))
}

describe('Provider pricing rules and rental settlement calculations', () => {
  const fetchMock = vi.fn<typeof fetch>()

  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('validates and creates provider pricing rules on the provider pricing management page', async () => {
    const user = userEvent.setup()
    const createdRule = buildPricingRule()

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['SHOP_OWNER']), 200))
      .mockResolvedValueOnce(jsonResponse([], 200))
      .mockResolvedValueOnce(jsonResponse([], 200))
      .mockResolvedValueOnce(jsonResponse(createdRule, 201))

    renderApp(['/login'])
    await signIn(user)
    await screen.findByRole('heading', { name: /Shop Owner Dashboard/i })

    await user.click(screen.getByRole('link', { name: /^Pricing Rules$/i }))
    expect(await screen.findByText(/No pricing rules configured yet/i)).toBeInTheDocument()

    // Trigger client-side validation errors (blank name, negative rate, >100% advance)
    await user.click(screen.getByRole('button', { name: /New pricing rule/i }))
    await user.clear(screen.getByLabelText(/Advance payment value/i))
    await user.type(screen.getByLabelText(/Advance payment value/i), '120')
    await user.click(screen.getByRole('button', { name: /Create pricing rule/i }))

    expect(await screen.findByText('Rule name is required.')).toBeInTheDocument()
    expect(screen.getByText('Rental rate must be greater than zero.')).toBeInTheDocument()
    expect(
      screen.getByText('Advance payment percentage must be between 0 and 100.'),
    ).toBeInTheDocument()

    // Submit valid pricing rule
    await user.type(screen.getByLabelText(/Rule name/i), 'Standard Studio Rule')
    await user.type(screen.getByLabelText(/Default rental rate/i), '5000')
    await user.clear(screen.getByLabelText(/Advance payment value/i))
    await user.type(screen.getByLabelText(/Advance payment value/i), '30')
    await user.clear(screen.getByLabelText(/Late fee amount/i))
    await user.type(screen.getByLabelText(/Late fee amount/i), '1500')
    await user.click(screen.getByRole('button', { name: /Create pricing rule/i }))

    expect(
      await screen.findByText(/Pricing rule "Standard Studio Rule" created\./i),
    ).toBeInTheDocument()
    expect(screen.getByText(/30% of rental/i)).toBeInTheDocument()
  })

  it('displays backend-calculated customer charge breakdown and hides totals when availability API fails', async () => {
    const user = userEvent.setup()
    const detail = buildItemDetail()

    fetchMock
      .mockResolvedValueOnce(jsonResponse(detail, 200))
      .mockResolvedValueOnce(
        jsonResponse({ status: 500, code: 'INTERNAL_ERROR', message: 'Pricing service error' }, 500),
      )
      .mockResolvedValueOnce(jsonResponse(buildAvailabilityWithBreakdown(), 200))

    renderApp([`/marketplace/items/${detail.id}`])
    await screen.findByRole('heading', { name: /Rode Boom Mic Kit/i })

    // First API call fails -> shows error and does NOT render misleading totals
    await user.click(screen.getByRole('button', { name: /Check availability/i }))
    expect(await screen.findByRole('alert')).toHaveTextContent(/Pricing service error/i)
    expect(screen.queryByText(/Advance due at reservation/i)).not.toBeInTheDocument()

    // Second API call succeeds -> renders full backend breakdown
    await user.click(screen.getByRole('button', { name: /Check availability/i }))
    expect(await screen.findByText(/Advance due at reservation/i)).toBeInTheDocument()
    expect(screen.getByText(/LKR 4,500\.00/i)).toBeInTheDocument()
    expect(screen.getByText(/Remaining due at pickup/i)).toBeInTheDocument()
    expect(screen.getByText(/LKR 10,500\.00/i)).toBeInTheDocument()
    expect(screen.getByText(/Cleaning & calibration fee/i)).toBeInTheDocument()
    expect(screen.getByText(/LKR 25,500\.00/i)).toBeInTheDocument()
  })

  it('lets a Provider calculate settlement, validate and record damage deductions, and lets a Customer view final settlement', async () => {
    const user = userEvent.setup()
    const reservation = buildReservation()
    const breakdown = buildBreakdown()
    const draftSettlement = buildSettlement()
    const damagedSettlement = buildSettlement({
      damageDeductionsTotal: 8500,
      totalDeductions: 11500,
      totalPayableAmount: 27000,
      depositDeductedAmount: 10000,
      finalRefundableAmount: 0,
      finalAdditionalAmountDue: 1500,
      lineItems: [
        ...draftSettlement.lineItems,
        {
          id: 'line-3',
          lineType: 'DAMAGE_DEDUCTION',
          amount: 8500,
          description: 'Bent microphone boom arm on return',
          rentalItemId: '11111111-1111-1111-1111-111111111111',
          rentalItemName: 'Rode Boom Mic Kit',
          inspectionId: null,
          recordedByName: 'Studio Manager',
          recordedAt: '2026-12-12T11:05:00Z',
        },
      ],
    })

    // 1. Provider calculates settlement & adds validated damage deduction
    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['SHOP_OWNER']), 200))
      .mockResolvedValueOnce(jsonResponse(reservation, 200))
      .mockResolvedValueOnce(jsonResponse(breakdown, 200))
      .mockResolvedValueOnce(jsonResponse([], 200))
      .mockResolvedValueOnce(
        jsonResponse({ status: 404, code: 'SETTLEMENT_NOT_FOUND', message: 'Not calculated' }, 404),
      )
      .mockResolvedValueOnce(jsonResponse(draftSettlement, 200))
      .mockResolvedValueOnce(jsonResponse(damagedSettlement, 201))

    renderApp(['/login'], `/reservations/${reservation.id}/settlement`)
    await signIn(user)
    await screen.findByRole('heading', { name: /Shop Owner Dashboard/i })

    await user.click(screen.getByRole('button', { name: 'GoToTarget' }))
    expect(
      await screen.findByRole('heading', { name: /Settlement · LND-20261212-SET00001/i }),
    ).toBeInTheDocument()

    // Calculate draft settlement
    await user.click(screen.getByRole('button', { name: /^Calculate settlement$/i }))
    expect(await screen.findByText(/LKR 7,000\.00/i)).toBeInTheDocument()

    // Trigger damage deduction validation
    await user.click(screen.getByRole('button', { name: /Add damage deduction/i }))
    expect(
      await screen.findByText('Deduction amount must be greater than zero.'),
    ).toBeInTheDocument()
    expect(screen.getByText('A clear damage deduction reason is required.')).toBeInTheDocument()

    // Submit valid damage deduction -> updates refund to 0 and additional due to LKR 1,500.00
    await user.type(screen.getByLabelText(/Deduction amount/i), '8500')
    await user.type(
      screen.getByLabelText(/Damage reason/i),
      'Bent microphone boom arm on return',
    )
    await user.click(screen.getByRole('button', { name: /Add damage deduction/i }))

    await waitFor(() => {
      expect(screen.getByText(/Bent microphone boom arm on return/i)).toBeInTheDocument()
    })
    expect(screen.getByText('LKR 1,500.00')).toBeInTheDocument()
    cleanup()

    // 2. Customer views finalized settlement breakdown & damage reason (no provider forms rendered)
    const finalizedSettlement = { ...damagedSettlement, status: 'FINALIZED' as const }
    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['CUSTOMER']), 200))
      .mockResolvedValueOnce(jsonResponse(reservation, 200))
      .mockResolvedValueOnce(jsonResponse(breakdown, 200))
      .mockResolvedValueOnce(jsonResponse(finalizedSettlement, 200))

    renderApp(['/login'], `/reservations/${reservation.id}/settlement`)
    await signIn(user)
    await screen.findByRole('heading', { name: /Customer Dashboard/i })
    await user.click(screen.getByRole('button', { name: 'GoToTarget' }))

    expect(await screen.findByText('Finalized')).toBeInTheDocument()
    expect(screen.getByText(/Bent microphone boom arm on return/i)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Add damage deduction/i })).not.toBeInTheDocument()
  })
})
