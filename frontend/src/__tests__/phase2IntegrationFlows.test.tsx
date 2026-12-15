import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useNavigate } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import { AuthProvider } from '../context/AuthProvider'
import type { AuthResponse, RoleCode } from '../types/auth'

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function buildAuth(roles: RoleCode[], email: string, fullName: string): AuthResponse {
  return {
    accessToken: `eyJ.synthetic.${roles[0].toLowerCase()}.token`,
    tokenType: 'Bearer',
    expiresInSeconds: 3600,
    user: {
      id: `user-${roles[0].toLowerCase()}-1`,
      fullName,
      email,
      phoneNumber: '+94771234567',
      accountStatus: 'ACTIVE',
      roles,
      createdAt: '2026-12-10T09:00:00Z',
      updatedAt: '2026-12-10T09:00:00Z',
    },
  }
}

function RouteJumpHelper({ targetPath, label }: { targetPath: string; label: string }) {
  const navigate = useNavigate()
  return (
    <button type="button" onClick={() => navigate(targetPath)}>
      {label}
    </button>
  )
}

function renderApp(
  initialEntries: string[],
  helpers?: Array<{ targetPath: string; label: string }>,
) {
  return render(
    <MemoryRouter initialEntries={initialEntries}>
      <AuthProvider>
        <App enableNotificationPolling />
        {helpers?.map((h) => (
          <RouteJumpHelper key={h.targetPath} targetPath={h.targetPath} label={h.label} />
        ))}
      </AuthProvider>
    </MemoryRouter>,
  )
}

async function signIn(user: ReturnType<typeof userEvent.setup>, email: string) {
  await user.type(screen.getByLabelText(/Email address/i), email)
  await user.type(screen.getByLabelText(/^Password$/i), 'StrongPass123!')
  await user.click(screen.getByRole('button', { name: /^Sign in$/i }))
}

describe('Phase 2 Cross-Module Frontend Integration & Security Flows (Issue #17)', () => {
  const fetchMock = vi.fn<typeof fetch>()

  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('redirects unauthenticated visitors from every protected Phase 2 route to login', async () => {
    const protectedRoutes = [
      '/notifications',
      '/reservations',
      '/shops',
      '/inventory',
      '/relocation/submissions',
      '/admin/users',
    ]

    for (const route of protectedRoutes) {
      const { unmount } = renderApp([route])
      expect(
        await screen.findByRole('heading', { name: /Sign in to Lendivo/i }),
      ).toBeInTheDocument()
      unmount()
    }
  })

  it('enforces strict role boundaries across Customer, Shop Owner, and Relocation Seller routes without logging out on 403', async () => {
    const user = userEvent.setup()

    fetchMock.mockImplementation(async (input) => {
      const url = String(input)
      if (url.endsWith('/api/auth/login')) {
        return jsonResponse(buildAuth(['CUSTOMER'], 'cust@lendivo.test', 'Amaya Customer'))
      }
      if (url.endsWith('/api/notifications/unread-count')) {
        return jsonResponse({ unreadCount: 0 })
      }
      return jsonResponse({}, 404)
    })

    renderApp(['/login'], [
      { targetPath: '/shops', label: 'Jump Shops' },
      { targetPath: '/relocation/submissions', label: 'Jump Relocation' },
      { targetPath: '/admin/providers', label: 'Jump Admin Providers' },
    ])

    await signIn(user, 'cust@lendivo.test')
    expect(await screen.findByRole('heading', { name: /Customer Dashboard/i })).toBeInTheDocument()

    // Attempt Shop Owner, Relocation Seller, and Admin routes as CUSTOMER -> Forbidden while staying signed in
    for (const btnLabel of ['Jump Shops', 'Jump Relocation', 'Jump Admin Providers']) {
      await user.click(screen.getByRole('button', { name: btnLabel }))
      expect(
        await screen.findByRole('heading', {
          name: /You do not have permission to view this page/i,
        }),
      ).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /Log out/i })).toBeInTheDocument()
    }
  })

  it('executes Customer Marketplace -> Item Detail -> Availability -> Reservation -> Notifications journey cleanly', async () => {
    const user = userEvent.setup()

    const mockCondition = {
      hasConditionNotes: false,
      preExistingDamage: null,
      wearAndTear: null,
      missingAccessories: null,
      specialNotes: null,
    }

    const mockItem = {
      id: 'item-p2-1',
      name: 'Sony A7 IV Phase 2 Kit',
      shortDescription: 'Mirrorless camera with 24-70mm lens',
      description: 'Mirrorless camera with 24-70mm lens and spare batteries',
      categoryId: 1,
      categoryName: 'Cameras & Photography',
      rentalRate: 9500,
      rentalRateUnit: 'DAILY',
      refundableDeposit: 20000,
      listedQuantity: 2,
      availabilityNote: 'Check date-based availability before booking.',
      itemLocation: 'Colombo 07 (Colombo)',
      primaryImageUrl: null,
      imageCount: 0,
      images: [],
      conditionSummary: mockCondition,
      condition: mockCondition,
      provider: {
        providerType: 'SHOP',
        displayName: 'Lanka Cine Hub',
        description: 'Cinema camera rentals',
        city: 'Colombo',
        district: 'Colombo',
        locationLabel: 'Colombo, Colombo',
        branchName: 'Colombo 07',
        operatingHours: '09:00-18:00',
        rentalTerms: 'Valid NIC required',
        verified: true,
      },
      createdAt: '2026-12-10T09:00:00Z',
      updatedAt: '2026-12-10T09:00:00Z',
    }

    let reservationCreated = false

    fetchMock.mockImplementation(async (input, init) => {
      const url = String(input)
      const method = (init?.method ?? 'GET').toUpperCase()

      if (url.endsWith('/api/auth/login')) {
        return jsonResponse(buildAuth(['CUSTOMER'], 'e2e@lendivo.test', 'Malith Customer'))
      }
      if (url.endsWith('/api/notifications/unread-count')) {
        return jsonResponse({ unreadCount: reservationCreated ? 1 : 0 })
      }
      if (url.endsWith('/api/marketplace/categories')) {
        return jsonResponse([{ id: 1, name: 'Cameras & Photography', description: null }])
      }
      if (url.includes('/api/marketplace/items/item-p2-1')) {
        return jsonResponse(mockItem)
      }
      if (url.includes('/api/marketplace/items')) {
        return jsonResponse({
          items: [mockItem],
          page: 0,
          size: 12,
          totalElements: 1,
          totalPages: 1,
          hasNext: false,
          hasPrevious: false,
        })
      }
      if (url.includes('/api/rental-items/item-p2-1/availability')) {
        return jsonResponse({
          itemId: 'item-p2-1',
          startDate: '2026-12-20',
          endDate: '2026-12-22',
          rentalDays: 3,
          totalQuantity: 2,
          reservedQuantity: 0,
          availableQuantity: 2,
          requestedQuantity: 1,
          available: true,
          unitRentalRate: 9500,
          rentalRateUnit: 'DAILY',
          depositPerUnit: 20000,
          estimatedRentalAmount: 28500,
          estimatedDepositAmount: 20000,
          estimatedTotalAmount: 48500,
        })
      }
      if (url.endsWith('/api/reservations') && method === 'POST') {
        reservationCreated = true
        return jsonResponse(
          {
            id: 'res-p2-1',
            reservationReference: 'LDV-P2-9001',
            status: 'RESERVED',
            nextOperationalStatus: 'ADVANCE_PAID',
            cancellable: true,
            startDate: '2026-12-20',
            endDate: '2026-12-22',
            rentalDays: 3,
            totalRentalAmount: 28500,
            totalDepositAmount: 20000,
            grandTotalAmount: 48500,
            notes: null,
            providerType: 'SHOP',
            providerDisplayName: 'Lanka Cine Studio',
            customerName: 'Malith Customer',
            customerPhone: '+94771234567',
            cancelledAt: null,
            cancellationReason: null,
            items: [],
            statusHistory: [],
            createdAt: '2026-12-15T09:00:00Z',
            updatedAt: '2026-12-15T09:00:00Z',
          },
          201,
        )
      }
      if (url.includes('/api/notifications')) {
        return jsonResponse({
          items: reservationCreated
            ? [
                {
                  id: 'notif-p2-1',
                  notificationType: 'RESERVATION_CREATED',
                  title: 'Reservation Confirmed (LDV-P2-9001)',
                  message: 'Your reservation LDV-P2-9001 has been confirmed.',
                  relatedEntityType: 'RESERVATION',
                  relatedEntityId: 'res-p2-1',
                  actionUrl: '/reservations',
                  read: false,
                  readAt: null,
                  createdAt: '2026-12-15T09:01:00Z',
                },
              ]
            : [],
          page: 0,
          size: 15,
          totalElements: reservationCreated ? 1 : 0,
          totalPages: reservationCreated ? 1 : 0,
          hasNext: false,
          hasPrevious: false,
          unreadCount: reservationCreated ? 1 : 0,
        })
      }
      return jsonResponse({}, 404)
    })

    renderApp(['/login'])
    await signIn(user, 'e2e@lendivo.test')
    expect(await screen.findByRole('heading', { name: /Customer Dashboard/i })).toBeInTheDocument()

    // Navigate to Marketplace and open item detail
    await user.click(screen.getByRole('link', { name: /^Marketplace$/i }))
    expect(await screen.findByText('Sony A7 IV Phase 2 Kit')).toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: /View details/i }))

    expect(
      await screen.findByRole('heading', { name: /Sony A7 IV Phase 2 Kit/i }),
    ).toBeInTheDocument()

    // Check availability, open reservation review, and confirm reservation
    await user.click(screen.getByRole('button', { name: /Check availability/i }))
    expect(await screen.findByText(/LKR 48,500\.00/i)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /Continue to reservation/i }))
    await user.click(await screen.findByRole('button', { name: /Confirm reservation/i }))
    expect(await screen.findByText(/LDV-P2-9001/i)).toBeInTheDocument()

    // Open Notification Bell and verify new reservation notification is visible
    await user.click(screen.getByRole('button', { name: /Notifications/i }))
    await waitFor(() => {
      expect(screen.getByText(/Reservation Confirmed \(LDV-P2-9001\)/i)).toBeInTheDocument()
    })
  })

  it('clears in-memory session and redirects to login when a Phase 2 API returns 401', async () => {
    const user = userEvent.setup()

    fetchMock.mockImplementation(async (input) => {
      const url = String(input)
      if (url.endsWith('/api/auth/login')) {
        return jsonResponse(buildAuth(['ADMIN'], 'admin@lendivo.test', 'Platform Admin'))
      }
      if (url.endsWith('/api/notifications/unread-count')) {
        return jsonResponse({ unreadCount: 0 })
      }
      if (url.endsWith('/api/admin/dashboard/summary')) {
        return jsonResponse(
          { status: 401, code: 'TOKEN_EXPIRED', message: 'Authentication token has expired.' },
          401,
        )
      }
      return jsonResponse({}, 404)
    })

    renderApp(['/login'])
    await signIn(user, 'admin@lendivo.test')

    expect(
      await screen.findByRole('heading', { name: /Sign in to Lendivo/i }),
    ).toBeInTheDocument()
    expect(
      screen.getByText(/Your session has expired\. Please sign in again\./i),
    ).toBeInTheDocument()
  })
})
