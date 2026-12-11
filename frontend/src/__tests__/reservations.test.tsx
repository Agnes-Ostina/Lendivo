import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useNavigate } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import { AuthProvider } from '../context/AuthProvider'
import type { AuthResponse, RoleCode } from '../types/auth'
import type { MarketplaceItemDetail } from '../types/marketplace'
import {
  addDaysIsoDate,
  getTodayIsoDate,
  type ItemAvailability,
  type ReservationDetail,
  type ReservationPageResponse,
  type ReservationSummary,
} from '../types/reservation'

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function buildLoginResponse(roles: RoleCode[]): AuthResponse {
  return {
    accessToken: 'eyJ.reservation.jwt.token',
    tokenType: 'Bearer',
    expiresInSeconds: 3600,
    user: {
      id: '77777777-7777-7777-7777-777777777777',
      fullName: roles.includes('CUSTOMER') ? 'Kasun Jayawardena' : 'Shop Manager',
      email: 'user@example.com',
      phoneNumber: '+94771234567',
      accountStatus: 'ACTIVE',
      roles,
      createdAt: '2026-12-11T10:00:00Z',
      updatedAt: '2026-12-11T10:00:00Z',
    },
  }
}

function buildItemDetail(): MarketplaceItemDetail {
  return {
    id: '11111111-1111-1111-1111-111111111111',
    name: 'Sony A7 IV Camera',
    description: 'Full-frame camera kit.',
    categoryId: 1,
    categoryName: 'Cameras & Photography',
    rentalRate: 5000,
    rentalRateUnit: 'DAILY',
    refundableDeposit: 15000,
    listedQuantity: 3,
    availabilityNote: 'Check dates below.',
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
      displayName: 'Colombo Pro Gear',
      description: 'Trusted rental shop.',
      city: 'Colombo',
      district: 'Colombo',
      locationLabel: 'Colombo',
      branchName: 'Colombo 03',
      operatingHours: 'Mon-Sat 08:30-18:00',
      rentalTerms: 'Valid NIC and deposit required.',
      verified: true,
    },
    createdAt: '2026-12-11T10:00:00Z',
    updatedAt: '2026-12-11T10:00:00Z',
  }
}

function buildAvailability(overrides: Partial<ItemAvailability> = {}): ItemAvailability {
  const today = getTodayIsoDate()
  return {
    itemId: '11111111-1111-1111-1111-111111111111',
    startDate: addDaysIsoDate(today, 2),
    endDate: addDaysIsoDate(today, 5),
    rentalDays: 3,
    totalQuantity: 3,
    reservedQuantity: 1,
    availableQuantity: 2,
    requestedQuantity: 2,
    available: true,
    unitRentalRate: 5000,
    rentalRateUnit: 'DAILY',
    depositPerUnit: 15000,
    estimatedRentalAmount: 30000,
    estimatedDepositAmount: 30000,
    estimatedTotalAmount: 60000,
    ...overrides,
  }
}

function buildReservationDetail(overrides: Partial<ReservationDetail> = {}): ReservationDetail {
  const today = getTodayIsoDate()
  return {
    id: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
    reservationReference: 'LND-20261211-AB12CD34',
    status: 'RESERVED',
    nextOperationalStatus: 'ADVANCE_PAID',
    cancellable: true,
    startDate: addDaysIsoDate(today, 2),
    endDate: addDaysIsoDate(today, 5),
    rentalDays: 3,
    totalRentalAmount: 30000,
    totalDepositAmount: 30000,
    grandTotalAmount: 60000,
    notes: 'Morning pickup',
    providerType: 'SHOP',
    providerDisplayName: 'Colombo Pro Gear',
    customerName: 'Kasun Jayawardena',
    customerPhone: '+94771234567',
    cancelledAt: null,
    cancellationReason: null,
    items: [
      {
        id: 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
        rentalItemId: '11111111-1111-1111-1111-111111111111',
        itemName: 'Sony A7 IV Camera',
        quantity: 2,
        unitRentalRate: 5000,
        rentalRateUnit: 'DAILY',
        depositPerUnit: 15000,
        lineRentalTotal: 30000,
        lineDepositTotal: 30000,
      },
    ],
    statusHistory: [
      {
        id: 'cccccccc-cccc-cccc-cccc-cccccccccccc',
        previousStatus: null,
        newStatus: 'RESERVED',
        changedByName: 'Kasun Jayawardena',
        note: 'Reservation created.',
        changedAt: '2026-12-11T10:15:00Z',
      },
    ],
    createdAt: '2026-12-11T10:15:00Z',
    updatedAt: '2026-12-11T10:15:00Z',
    ...overrides,
  }
}

function buildSummaryPage(detail: ReservationDetail): ReservationPageResponse<ReservationSummary> {
  return {
    items: [
      {
        id: detail.id,
        reservationReference: detail.reservationReference,
        status: detail.status,
        nextOperationalStatus: detail.nextOperationalStatus,
        cancellable: detail.cancellable,
        startDate: detail.startDate,
        endDate: detail.endDate,
        rentalDays: detail.rentalDays,
        totalRentalAmount: detail.totalRentalAmount,
        totalDepositAmount: detail.totalDepositAmount,
        grandTotalAmount: detail.grandTotalAmount,
        providerType: detail.providerType,
        providerDisplayName: detail.providerDisplayName,
        customerName: detail.customerName,
        items: detail.items,
        createdAt: detail.createdAt,
        updatedAt: detail.updatedAt,
      },
    ],
    page: 0,
    size: 10,
    totalElements: 1,
    totalPages: 1,
    hasNext: false,
    hasPrevious: false,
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

describe('Date-based availability and rental reservation workflows', () => {
  const fetchMock = vi.fn<typeof fetch>()

  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('validates dates, checks availability (unavailable and available), prevents duplicate submit, and confirms reservation', async () => {
    const user = userEvent.setup()
    const today = getTodayIsoDate()
    const start = addDaysIsoDate(today, 2)
    const end = addDaysIsoDate(today, 5)
    const detail = buildItemDetail()
    const reservation = buildReservationDetail()

    let resolveCreate!: (res: Response) => void
    const pendingCreate = new Promise<Response>((resolve) => {
      resolveCreate = resolve
    })

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['CUSTOMER']), 200))
      .mockResolvedValueOnce(jsonResponse(detail, 200))
      .mockResolvedValueOnce(
        jsonResponse(
          buildAvailability({ availableQuantity: 0, available: false, requestedQuantity: 2 }),
          200,
        ),
      )
      .mockResolvedValueOnce(jsonResponse(buildAvailability(), 200))
      .mockReturnValueOnce(pendingCreate)

    renderApp(['/login'], `/marketplace/items/${detail.id}`)
    await signIn(user)
    expect(await screen.findByRole('heading', { name: /Customer Dashboard/i })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'GoToTarget' }))
    expect(await screen.findByRole('heading', { name: /Sony A7 IV Camera/i })).toBeInTheDocument()

    // Invalid date range (end <= start) caught client-side
    const startInput = screen.getByLabelText(/Start date/i)
    const endInput = screen.getByLabelText(/End date/i)
    fireEvent.change(startInput, { target: { value: end } })
    fireEvent.change(endInput, { target: { value: start } })
    await user.click(screen.getByRole('button', { name: /Check availability/i }))
    expect(await screen.findByText(/End date must be after start date\./i)).toBeInTheDocument()

    // Valid dates -> first check returns Unavailable
    fireEvent.change(startInput, { target: { value: start } })
    fireEvent.change(endInput, { target: { value: end } })
    fireEvent.change(screen.getByLabelText(/Quantity/i), { target: { value: '2' } })
    await user.click(screen.getByRole('button', { name: /Check availability/i }))
    expect(await screen.findByText(/Unavailable:/i)).toBeInTheDocument()

    // Second check returns Available -> proceed to confirmation
    await user.click(screen.getByRole('button', { name: /Check availability/i }))
    expect(await screen.findByText(/Available!/i)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /Continue to reservation/i }))
    expect(screen.getByRole('heading', { name: /Confirm reservation/i })).toBeInTheDocument()

    // Click Confirm -> button disables immediately to prevent duplicate submissions
    const confirmBtn = screen.getByRole('button', { name: /^Confirm reservation$/i })
    await user.click(confirmBtn)
    expect(screen.getByRole('button', { name: /Confirming reservation\.\.\./i })).toBeDisabled()

    // Resolve API response -> confirmation banner with reference shown
    resolveCreate(jsonResponse(reservation, 201))
    expect(
      await screen.findByRole('heading', { name: /Reference: LND-20261211-AB12CD34/i }),
    ).toBeInTheDocument()
  })

  it('displays API failure cleanly when reservation submission conflicts', async () => {
    const user = userEvent.setup()
    const detail = buildItemDetail()

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['CUSTOMER']), 200))
      .mockResolvedValueOnce(jsonResponse(detail, 200))
      .mockResolvedValueOnce(jsonResponse(buildAvailability(), 200))
      .mockResolvedValueOnce(
        jsonResponse(
          {
            status: 409,
            code: 'INSUFFICIENT_AVAILABILITY',
            message: 'Insufficient availability for Sony A7 IV Camera.',
          },
          409,
        ),
      )

    renderApp(['/login'], `/marketplace/items/${detail.id}`)
    await signIn(user)
    await user.click(screen.getByRole('button', { name: 'GoToTarget' }))
    await screen.findByRole('heading', { name: /Sony A7 IV Camera/i })

    await user.click(screen.getByRole('button', { name: /Check availability/i }))
    await screen.findByText(/Available!/i)
    await user.click(screen.getByRole('button', { name: /Continue to reservation/i }))
    await user.click(screen.getByRole('button', { name: /^Confirm reservation$/i }))

    expect(
      await screen.findByText(/Insufficient availability for Sony A7 IV Camera\./i),
    ).toBeInTheDocument()
  })

  it('lets a Customer view their reservations, inspect status history, and cancel an eligible reservation', async () => {
    const user = userEvent.setup()
    const initial = buildReservationDetail()
    const cancelled = buildReservationDetail({
      status: 'CANCELLED',
      nextOperationalStatus: null,
      cancellable: false,
      cancellationReason: 'Trip rescheduled',
      statusHistory: [
        ...initial.statusHistory,
        {
          id: 'dddddddd-dddd-dddd-dddd-dddddddddddd',
          previousStatus: 'RESERVED',
          newStatus: 'CANCELLED',
          changedByName: 'Kasun Jayawardena',
          note: 'Cancelled: Trip rescheduled',
          changedAt: '2026-12-11T11:00:00Z',
        },
      ],
    })

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['CUSTOMER']), 200))
      .mockResolvedValueOnce(jsonResponse(buildSummaryPage(initial), 200))
      .mockResolvedValueOnce(jsonResponse(initial, 200))
      .mockResolvedValueOnce(jsonResponse(cancelled, 200))
      .mockResolvedValueOnce(jsonResponse(buildSummaryPage(cancelled), 200))

    renderApp(['/login'])
    await signIn(user)
    expect(await screen.findByRole('heading', { name: /Customer Dashboard/i })).toBeInTheDocument()

    await user.click(screen.getAllByRole('link', { name: /^My Reservations$/i })[0])
    expect(
      await screen.findByRole('heading', { name: /LND-20261211-AB12CD34/i }),
    ).toBeInTheDocument()
    expect(screen.getByText('Reservation created.')).toBeInTheDocument()

    // Cancel reservation via confirmation dialog
    await user.type(screen.getByLabelText(/Action note \/ cancellation reason/i), 'Trip rescheduled')
    await user.click(screen.getByRole('button', { name: /^Cancel reservation$/i }))
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /Confirm cancellation/i }))

    await waitFor(() => {
      expect(
        screen.getByText(/Reservation LND-20261211-AB12CD34 has been cancelled\./i),
      ).toBeInTheDocument()
    })
    expect(screen.getByText('Cancelled: Trip rescheduled')).toBeInTheDocument()
  })

  it('lets a Provider manage reservations, advance workflow status, and enforces role access restrictions', async () => {
    const user = userEvent.setup()
    const reserved = buildReservationDetail()
    const advancePaid = buildReservationDetail({
      status: 'ADVANCE_PAID',
      nextOperationalStatus: 'RENTED',
      statusHistory: [
        ...reserved.statusHistory,
        {
          id: 'eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee',
          previousStatus: 'RESERVED',
          newStatus: 'ADVANCE_PAID',
          changedByName: 'Shop Manager',
          note: 'Counter advance confirmed',
          changedAt: '2026-12-11T12:00:00Z',
        },
      ],
    })

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['SHOP_OWNER']), 200))
      .mockResolvedValueOnce(jsonResponse(buildSummaryPage(reserved), 200))
      .mockResolvedValueOnce(jsonResponse(reserved, 200))
      .mockResolvedValueOnce(jsonResponse(advancePaid, 200))
      .mockResolvedValueOnce(jsonResponse(buildSummaryPage(advancePaid), 200))

    renderApp(['/login'], '/reservations')
    await signIn(user)
    expect(await screen.findByRole('heading', { name: /Shop Owner Dashboard/i })).toBeInTheDocument()

    await user.click(screen.getByRole('link', { name: /^Reservations$/i }))
    expect(
      await screen.findByRole('heading', { name: /LND-20261211-AB12CD34/i }),
    ).toBeInTheDocument()

    await user.type(
      screen.getByLabelText(/Action note \/ cancellation reason/i),
      'Counter advance confirmed',
    )
    await user.click(screen.getByRole('button', { name: /^Confirm advance payment$/i }))
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    const dialogButtons = screen.getAllByRole('button', { name: /^Confirm advance payment$/i })
    await user.click(dialogButtons[dialogButtons.length - 1])

    await waitFor(() => {
      expect(
        screen.getByText(/Reservation LND-20261211-AB12CD34 updated to Advance Paid\./i),
      ).toBeInTheDocument()
    })
    expect(screen.getByRole('button', { name: /Mark as rented/i })).toBeInTheDocument()

    // Shop owner attempting to open customer-only /reservations is forbidden
    await user.click(screen.getByRole('button', { name: 'GoToTarget' }))
    expect(
      await screen.findByRole('heading', { name: /You do not have permission to view this page/i }),
    ).toBeInTheDocument()
    cleanup()
  })
})
