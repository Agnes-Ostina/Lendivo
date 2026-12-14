import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import { AuthProvider } from '../context/AuthProvider'
import type {
  AdminAuditLog,
  AdminDashboardSummary,
  AdminListingDetail,
  AdminListingSummary,
  AdminPageResponse,
  AdminPaymentSummary,
  AdminProviderDetail,
  AdminProviderSummary,
  AdminReservationSummary,
  AdminUserDetail,
  AdminUserSummary,
} from '../types/admin'
import type { AuthResponse, RoleCode } from '../types/auth'
import type { PaymentTransaction } from '../types/payment'
import type { ReservationDetail } from '../types/reservation'

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function buildAuth(roles: RoleCode[], id = '11111111-1111-1111-1111-111111111111'): AuthResponse {
  return {
    accessToken: 'eyJ.synthetic.admin.token',
    tokenType: 'Bearer',
    expiresInSeconds: 3600,
    user: {
      id,
      fullName: roles.includes('ADMIN') ? 'Nadeesha Admin' : 'Kasun Customer',
      email: roles.includes('ADMIN') ? 'admin@lendivo.lk' : 'kasun@example.com',
      phoneNumber: '+94770000001',
      accountStatus: 'ACTIVE',
      roles,
      createdAt: '2026-12-01T08:00:00Z',
      updatedAt: '2026-12-01T08:00:00Z',
    },
  }
}

function makePage<T>(items: T[]): AdminPageResponse<T> {
  return {
    items,
    page: 0,
    size: 12,
    totalElements: items.length,
    totalPages: items.length > 0 ? 1 : 0,
    hasNext: false,
    hasPrevious: false,
  }
}

const sampleSummary: AdminDashboardSummary = {
  totalUsers: 18,
  activeUsers: 16,
  disabledUsers: 2,
  usersByRole: {
    CUSTOMER: 8,
    SHOP_OWNER: 4,
    INDIVIDUAL_LENDER: 3,
    RELOCATION_SELLER: 2,
    ADMIN: 1,
  },
  totalProviders: 9,
  pendingProviders: 3,
  approvedProviders: 4,
  rejectedProviders: 1,
  notRequiredProviders: 1,
  totalListings: 24,
  publishedListings: 17,
  draftListings: 3,
  unpublishedListings: 2,
  deactivatedListings: 2,
  totalReservations: 11,
  reservationsByStatus: {
    RESERVED: 4,
    ADVANCE_PAID: 3,
    FINAL_SETTLEMENT: 4,
  },
  totalPaymentTransactions: 9,
  paymentsByStatus: {
    SUCCEEDED: 6,
    PENDING: 2,
    FAILED: 1,
  },
  recentAuditLogs: [
    {
      id: 'audit-001',
      adminUserId: '11111111-1111-1111-1111-111111111111',
      adminName: 'Nadeesha Admin',
      adminEmail: 'admin@lendivo.lk',
      actionType: 'PROVIDER_APPROVED',
      targetEntityType: 'PROVIDER_PROFILE',
      targetEntityId: 'prov-001',
      previousStatus: 'PENDING',
      newStatus: 'APPROVED',
      reason: 'Verified business registration',
      summary: 'Approved provider Colombo Camera Hub',
      createdAt: '2026-12-14T10:00:00Z',
    },
  ],
}

const sampleUserSummary: AdminUserSummary = {
  id: '22222222-2222-2222-2222-222222222222',
  fullName: 'Sahan Perera',
  email: 'sahan@example.com',
  phoneNumber: '+94771234567',
  accountStatus: 'ACTIVE',
  roles: ['CUSTOMER'],
  createdAt: '2026-12-01T08:00:00Z',
  updatedAt: '2026-12-01T08:00:00Z',
}

const sampleUserDetail: AdminUserDetail = {
  ...sampleUserSummary,
  reservationCount: 3,
  paymentTransactionCount: 2,
  providerProfiles: [],
}

const sampleProviderSummary: AdminProviderSummary = {
  id: '33333333-3333-3333-3333-333333333333',
  userId: '44444444-4444-4444-4444-444444444444',
  ownerFullName: 'Ruwani Silva',
  ownerEmail: 'ruwani@shop.lk',
  ownerAccountStatus: 'ACTIVE',
  providerType: 'SHOP_OWNER',
  displayName: 'Kandy Gear Rentals',
  city: 'Kandy',
  district: 'Kandy',
  verificationStatus: 'PENDING',
  reviewable: true,
  createdAt: '2026-12-05T09:00:00Z',
  updatedAt: '2026-12-05T09:00:00Z',
}

const sampleProviderDetail: AdminProviderDetail = {
  ...sampleProviderSummary,
  contactPersonName: 'Ruwani Silva',
  contactEmail: 'contact@kandygear.lk',
  contactPhone: '+94812223344',
  addressLine: '42 Peradeniya Road',
  postalCode: '20000',
  description: 'Audio and camping rental shop',
  nicNumber: '199212345678',
  requiresAdminReview: true,
  verificationNote: null,
  verifiedByUserId: null,
  verifiedByName: null,
  verifiedAt: null,
  shopCount: 1,
}

const sampleListingSummary: AdminListingSummary = {
  id: '55555555-5555-5555-5555-555555555555',
  name: 'Sony FX3 Cinema Camera',
  categoryId: 1,
  categoryName: 'Cameras & Photography',
  ownerType: 'SHOP',
  shopId: 'shop-1',
  shopName: 'Kandy Gear Rentals',
  providerProfileId: sampleProviderSummary.id,
  providerDisplayName: 'Kandy Gear Rentals',
  rentalRate: 12000,
  rentalRateUnit: 'DAILY',
  refundableDeposit: 25000,
  totalQuantity: 2,
  listingStatus: 'PUBLISHED',
  moderationReason: null,
  createdAt: '2026-12-06T09:00:00Z',
  updatedAt: '2026-12-06T09:00:00Z',
}

const sampleListingDetail: AdminListingDetail = {
  ...sampleListingSummary,
  description: 'Full-frame cinema camera with 24-70mm lens.',
  ownerEmail: 'ruwani@shop.lk',
  moderatedByUserId: null,
  moderatedByName: null,
  moderatedAt: null,
  condition: null,
  images: [],
}

const sampleReservationSummary: AdminReservationSummary = {
  id: '66666666-6666-6666-6666-666666666666',
  reservationReference: 'LDV-2026-0042',
  status: 'ADVANCE_PAID',
  customerId: sampleUserSummary.id,
  customerName: 'Sahan Perera',
  customerEmail: 'sahan@example.com',
  providerUserId: sampleProviderSummary.userId,
  providerDisplayName: 'Kandy Gear Rentals',
  providerType: 'SHOP',
  shopName: 'Kandy Gear Rentals',
  startDate: '2026-12-20',
  endDate: '2026-12-22',
  rentalDays: 3,
  totalRentalAmount: 36000,
  totalDepositAmount: 25000,
  createdAt: '2026-12-10T10:00:00Z',
  updatedAt: '2026-12-10T11:00:00Z',
}

const sampleReservationDetail: ReservationDetail = {
  id: sampleReservationSummary.id,
  reservationReference: 'LDV-2026-0042',
  status: 'ADVANCE_PAID',
  nextOperationalStatus: 'RENTED',
  cancellable: true,
  startDate: '2026-12-20',
  endDate: '2026-12-22',
  rentalDays: 3,
  totalRentalAmount: 36000,
  totalDepositAmount: 25000,
  grandTotalAmount: 61000,
  notes: 'Morning pickup',
  providerType: 'SHOP',
  providerDisplayName: 'Kandy Gear Rentals',
  customerName: 'Sahan Perera',
  customerPhone: '+94771234567',
  cancelledAt: null,
  cancellationReason: null,
  items: [
    {
      id: 'line-1',
      rentalItemId: sampleListingSummary.id,
      itemName: 'Sony FX3 Cinema Camera',
      quantity: 1,
      unitRentalRate: 12000,
      rentalRateUnit: 'DAILY',
      depositPerUnit: 25000,
      lineRentalTotal: 36000,
      lineDepositTotal: 25000,
    },
  ],
  statusHistory: [
    {
      id: 'hist-1',
      previousStatus: null,
      newStatus: 'RESERVED',
      changedByName: 'Sahan Perera',
      note: 'Reservation created',
      changedAt: '2026-12-10T10:00:00Z',
    },
  ],
  createdAt: '2026-12-10T10:00:00Z',
  updatedAt: '2026-12-10T11:00:00Z',
}

const samplePaymentSummary: AdminPaymentSummary = {
  id: '77777777-7777-7777-7777-777777777777',
  internalReference: 'LDV-PAY-2026-9901',
  externalGatewayReference: 'PH-SBX-8821',
  reservationId: sampleReservationSummary.id,
  reservationReference: 'LDV-2026-0042',
  customerId: sampleUserSummary.id,
  customerName: 'Sahan Perera',
  providerDisplayName: 'Kandy Gear Rentals',
  paymentMethod: 'PAYHERE_ONLINE',
  paymentPurpose: 'ADVANCE_PAYMENT',
  gatewayName: 'PAYHERE_SANDBOX',
  amount: 10800,
  currency: 'LKR',
  status: 'SUCCEEDED',
  succeededAt: '2026-12-10T11:00:00Z',
  createdAt: '2026-12-10T10:55:00Z',
}

const samplePaymentDetail: PaymentTransaction = {
  id: samplePaymentSummary.id,
  reservationId: sampleReservationSummary.id,
  reservationReference: 'LDV-2026-0042',
  reservationStatus: 'ADVANCE_PAID',
  chargeBreakdownId: 'cb-1',
  settlementId: null,
  customerId: sampleUserSummary.id,
  customerName: 'Sahan Perera',
  providerProfileId: sampleProviderSummary.id,
  providerDisplayName: 'Kandy Gear Rentals',
  paymentMethod: 'PAYHERE_ONLINE',
  paymentPurpose: 'ADVANCE_PAYMENT',
  amount: 10800,
  currency: 'LKR',
  internalReference: 'LDV-PAY-2026-9901',
  externalGatewayReference: 'PH-SBX-8821',
  status: 'SUCCEEDED',
  gatewayName: 'PAYHERE_SANDBOX',
  failureReason: null,
  succeededAt: '2026-12-10T11:00:00Z',
  createdAt: '2026-12-10T10:55:00Z',
  updatedAt: '2026-12-10T11:00:00Z',
  attempts: [],
  physicalConfirmation: null,
  callbacks: [
    {
      id: 'cb-log-1',
      gatewayEventReference: 'PH-SBX-8821',
      gatewayStatusCode: '2',
      reportedAmount: 10800,
      reportedCurrency: 'LKR',
      signatureValid: true,
      processingStatus: 'PROCESSED',
      processingResult: 'Verified sandbox payment callback.',
      receivedAt: '2026-12-10T11:00:00Z',
    },
  ],
}

const sampleAuditLog: AdminAuditLog = sampleSummary.recentAuditLogs[0]

function renderApp(initialEntries: string[]) {
  return render(
    <MemoryRouter initialEntries={initialEntries}>
      <AuthProvider>
        <App />
      </AuthProvider>
    </MemoryRouter>,
  )
}

async function signInAsAdmin(user: ReturnType<typeof userEvent.setup>) {
  await user.type(screen.getByLabelText(/Email address/i), 'admin@lendivo.lk')
  await user.type(screen.getByLabelText(/^Password$/i), 'AdminPass123!')
  await user.click(screen.getByRole('button', { name: /^Sign in$/i }))
  expect(await screen.findByRole('heading', { name: /^Admin Dashboard$/i })).toBeInTheDocument()
}

describe('Admin Dashboard and Platform Management (Issue #15)', () => {
  const fetchMock = vi.fn<typeof fetch>()

  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('blocks non-admin users from admin management routes', async () => {
    const user = userEvent.setup()
    fetchMock.mockResolvedValueOnce(jsonResponse(buildAuth(['CUSTOMER'], 'cust-1')))

    renderApp(['/login'])
    await user.type(screen.getByLabelText(/Email address/i), 'kasun@example.com')
    await user.type(screen.getByLabelText(/^Password$/i), 'CustomerPass123!')
    await user.click(screen.getByRole('button', { name: /^Sign in$/i }))

    expect(
      await screen.findByRole('heading', { name: /Customer Dashboard/i }),
    ).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Admin Dashboard/i })).not.toBeInTheDocument()
  })

  it('renders admin dashboard summary, distributions, recent audit logs, and handles retry on error', async () => {
    const user = userEvent.setup()
    let summaryCalls = 0

    fetchMock.mockImplementation(async (input) => {
      const url = String(input)
      if (url.endsWith('/api/auth/login')) {
        return jsonResponse(buildAuth(['ADMIN']))
      }
      if (url.endsWith('/api/admin/dashboard/summary')) {
        summaryCalls += 1
        if (summaryCalls === 1) {
          return jsonResponse(
            { status: 500, code: 'SERVER_ERROR', message: 'Temporary database load.' },
            500,
          )
        }
        return jsonResponse(sampleSummary)
      }
      return jsonResponse({}, 404)
    })

    renderApp(['/login'])
    await signInAsAdmin(user)

    expect(await screen.findByText(/Temporary database load\./i)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^Retry$/i }))

    expect(await screen.findByText('18')).toBeInTheDocument()
    expect(screen.getByText(/Users by Role/i)).toBeInTheDocument()
    expect(screen.getByText(/Provider Verification Status/i)).toBeInTheDocument()
    expect(screen.getByText(/Approved provider Colombo Camera Hub/i)).toBeInTheDocument()
  })

  it('manages users, provider verification, listing moderation, reservations, payments, and audit logs', async () => {
    const user = userEvent.setup()
    let currentUserStatus: 'ACTIVE' | 'DISABLED' = 'ACTIVE'
    let currentProviderStatus: 'PENDING' | 'APPROVED' | 'REJECTED' = 'PENDING'
    let currentListingStatus: 'PUBLISHED' | 'DEACTIVATED' | 'UNPUBLISHED' = 'PUBLISHED'

    fetchMock.mockImplementation(async (input, init) => {
      const url = String(input)
      const method = (init?.method ?? 'GET').toUpperCase()

      if (url.endsWith('/api/auth/login')) {
        return jsonResponse(buildAuth(['ADMIN']))
      }
      if (url.endsWith('/api/admin/dashboard/summary')) {
        return jsonResponse(sampleSummary)
      }
      if (url.includes('/api/admin/users/') && url.endsWith('/status') && method === 'PATCH') {
        const body = JSON.parse(String(init?.body ?? '{}'))
        currentUserStatus = body.targetStatus
        return jsonResponse({ ...sampleUserDetail, accountStatus: currentUserStatus })
      }
      if (url.includes(`/api/admin/users/${sampleUserSummary.id}`)) {
        return jsonResponse({ ...sampleUserDetail, accountStatus: currentUserStatus })
      }
      if (url.includes('/api/admin/users')) {
        return jsonResponse(makePage([{ ...sampleUserSummary, accountStatus: currentUserStatus }]))
      }
      if (url.endsWith('/approve') && method === 'POST') {
        currentProviderStatus = 'APPROVED'
        return jsonResponse({
          ...sampleProviderDetail,
          verificationStatus: 'APPROVED',
          reviewable: false,
          verifiedByName: 'Nadeesha Admin',
        })
      }
      if (url.includes(`/api/admin/providers/${sampleProviderSummary.id}`)) {
        return jsonResponse({
          ...sampleProviderDetail,
          verificationStatus: currentProviderStatus,
          reviewable: currentProviderStatus === 'PENDING',
        })
      }
      if (url.includes('/api/admin/providers')) {
        return jsonResponse(
          makePage([
            {
              ...sampleProviderSummary,
              verificationStatus: currentProviderStatus,
              reviewable: currentProviderStatus === 'PENDING',
            },
          ]),
        )
      }
      if (url.includes('/api/catalogue/categories')) {
        return jsonResponse([{ id: 1, name: 'Cameras & Photography', description: null }])
      }
      if (url.endsWith('/deactivate') && method === 'POST') {
        currentListingStatus = 'DEACTIVATED'
        return jsonResponse({
          ...sampleListingDetail,
          listingStatus: 'DEACTIVATED',
          moderationReason: 'Policy violation',
          moderatedByName: 'Nadeesha Admin',
        })
      }
      if (url.endsWith('/reactivate') && method === 'POST') {
        currentListingStatus = 'UNPUBLISHED'
        return jsonResponse({
          ...sampleListingDetail,
          listingStatus: 'UNPUBLISHED',
          moderationReason: null,
        })
      }
      if (url.includes(`/api/admin/listings/${sampleListingSummary.id}`)) {
        return jsonResponse({ ...sampleListingDetail, listingStatus: currentListingStatus })
      }
      if (url.includes('/api/admin/listings')) {
        return jsonResponse(
          makePage([{ ...sampleListingSummary, listingStatus: currentListingStatus }]),
        )
      }
      if (url.includes(`/api/admin/reservations/${sampleReservationSummary.id}`)) {
        return jsonResponse(sampleReservationDetail)
      }
      if (url.includes('/api/admin/reservations')) {
        return jsonResponse(makePage([sampleReservationSummary]))
      }
      if (url.includes(`/api/admin/payments/${samplePaymentSummary.id}`)) {
        return jsonResponse(samplePaymentDetail)
      }
      if (url.includes('/api/admin/payments')) {
        return jsonResponse(makePage([samplePaymentSummary]))
      }
      if (url.includes('/api/admin/audit-logs')) {
        return jsonResponse(makePage([sampleAuditLog]))
      }
      return jsonResponse({}, 404)
    })

    renderApp(['/login'])
    await signInAsAdmin(user)

    const adminNav = screen.getByRole('navigation', { name: /Admin management sections/i })

    // 1. User Management: inspect -> require reason -> confirm disable -> reactivate
    await user.click(within(adminNav).getByRole('link', { name: /^Users$/i }))
    expect(await screen.findByText('Sahan Perera')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^Inspect$/i }))
    expect(await screen.findByText(/Historical Reservations/i)).toBeInTheDocument()

    await user.type(screen.getByLabelText(/Reason for disabling account/i), 'Repeated no-shows')
    await user.click(screen.getByRole('button', { name: /^Disable Account$/i }))
    expect(await screen.findByRole('dialog')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^Confirm Disable$/i }))
    expect(await screen.findByText(/Disabled account for Sahan Perera/i)).toBeInTheDocument()

    // 2. Provider Verification: review -> confirm approve
    await user.click(within(adminNav).getByRole('link', { name: /^Providers$/i }))
    expect(await screen.findByText('Kandy Gear Rentals')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^Review$/i }))
    expect(await screen.findByText(/199212345678/i)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^Approve Provider$/i }))
    expect(await screen.findByRole('dialog')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^Confirm Approve$/i }))
    expect(await screen.findByText(/Approved provider "Kandy Gear Rentals"/i)).toBeInTheDocument()

    // 3. Listing Moderation: inspect -> deactivate -> reactivate to UNPUBLISHED
    await user.click(within(adminNav).getByRole('link', { name: /^Listings$/i }))
    expect(await screen.findByText('Sony FX3 Cinema Camera')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^Inspect$/i }))
    await user.type(
      await screen.findByLabelText(/Moderation reason for deactivation/i),
      'Policy violation',
    )
    await user.click(screen.getByRole('button', { name: /^Deactivate Listing$/i }))
    await user.click(await screen.findByRole('button', { name: /^Confirm Deactivate$/i }))
    expect(
      await screen.findByText(/Deactivated listing "Sony FX3 Cinema Camera"/i),
    ).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /^Reactivate to Unpublished$/i }))
    await user.click(await screen.findByRole('button', { name: /^Confirm Reactivate$/i }))
    expect(
      await screen.findByText(/Reactivated listing "Sony FX3 Cinema Camera" to UNPUBLISHED/i),
    ).toBeInTheDocument()

    // 4. Reservations Overview (read-only)
    await user.click(within(adminNav).getByRole('link', { name: /^Reservations$/i }))
    expect(await screen.findByText('LDV-2026-0042')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^View$/i }))
    expect(await screen.findByText(/Reservation created/i)).toBeInTheDocument()

    // 5. Payments Overview (read-only)
    await user.click(within(adminNav).getByRole('link', { name: /^Payments$/i }))
    expect(await screen.findByText('LDV-PAY-2026-9901')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^View$/i }))
    expect(await screen.findByText(/Verified sandbox payment callback\./i)).toBeInTheDocument()
    expect(screen.getByText(/strictly read-only/i)).toBeInTheDocument()

    // 6. Audit Logs
    await user.click(within(adminNav).getByRole('link', { name: /^Audit Logs$/i }))
    await waitFor(() => {
      expect(screen.getByText(/Approved provider Colombo Camera Hub/i)).toBeInTheDocument()
    })
  })
})
