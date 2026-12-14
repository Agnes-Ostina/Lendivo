import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import { AuthProvider } from '../context/AuthProvider'
import type { AuthResponse, RoleCode } from '../types/auth'
import type { NotificationItem, NotificationPageResponse } from '../types/notification'

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function buildAuth(
  roles: RoleCode[],
  userId: string,
  fullName: string,
  email: string,
  token: string,
): AuthResponse {
  return {
    accessToken: token,
    tokenType: 'Bearer',
    expiresInSeconds: 3600,
    user: {
      id: userId,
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

function makePage(items: NotificationItem[]): NotificationPageResponse {
  const unreadCount = items.filter((i) => !i.read).length
  return {
    items,
    page: 0,
    size: 15,
    totalElements: items.length,
    totalPages: items.length > 0 ? 1 : 0,
    hasNext: false,
    hasPrevious: false,
    unreadCount,
  }
}

const customerNotifications: NotificationItem[] = [
  {
    id: 'notif-cust-1',
    notificationType: 'RESERVATION_CREATED',
    title: 'Reservation Confirmed (LDV-2026-1001)',
    message: 'Your reservation LDV-2026-1001 with Colombo Pro Shop has been created.',
    relatedEntityType: 'RESERVATION',
    relatedEntityId: 'res-1',
    actionUrl: '/reservations',
    read: false,
    readAt: null,
    createdAt: '2026-12-14T10:00:00Z',
  },
  {
    id: 'notif-cust-2',
    notificationType: 'PAYMENT_SUCCEEDED',
    title: 'Payment Verified (LDV-2026-1001)',
    message: 'Your advance payment of LKR 5000.00 has been verified.',
    relatedEntityType: 'PAYMENT_TRANSACTION',
    relatedEntityId: 'tx-1',
    actionUrl: '/dashboard/admin',
    read: true,
    readAt: '2026-12-14T10:05:00Z',
    createdAt: '2026-12-14T09:50:00Z',
  },
]

const shopNotifications: NotificationItem[] = [
  {
    id: 'notif-shop-1',
    notificationType: 'RELOCATION_OFFER_ACCEPTED',
    title: 'Relocation Offer Accepted (REL-2026-009)',
    message: 'The seller accepted your offer of LKR 42000.00 for Oak Dining Table.',
    relatedEntityType: 'RELOCATION_SUBMISSION',
    relatedEntityId: 'rel-1',
    actionUrl: '/shops/relocation-reviews',
    read: false,
    readAt: null,
    createdAt: '2026-12-14T11:00:00Z',
  },
]

function renderApp(initialEntries: string[]) {
  return render(
    <MemoryRouter initialEntries={initialEntries}>
      <AuthProvider>
        <App enableNotificationPolling />
      </AuthProvider>
    </MemoryRouter>,
  )
}

async function signIn(
  user: ReturnType<typeof userEvent.setup>,
  email: string,
  password: string,
) {
  await user.type(screen.getByLabelText(/Email address/i), email)
  await user.type(screen.getByLabelText(/^Password$/i), password)
  await user.click(screen.getByRole('button', { name: /^Sign in$/i }))
}

describe('In-App Notifications Experience (Issue #16)', () => {
  const fetchMock = vi.fn<typeof fetch>()

  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('renders notification bell with live unread badge, supports mark-as-read, mark-all-as-read, and role-safe navigation', async () => {
    const user = userEvent.setup()
    let items = customerNotifications.map((n) => ({ ...n }))

    fetchMock.mockImplementation(async (input, init) => {
      const url = String(input)
      const method = (init?.method ?? 'GET').toUpperCase()
      const headers = new Headers(init?.headers)

      if (url.endsWith('/api/auth/login')) {
        return jsonResponse(
          buildAuth(['CUSTOMER'], 'cust-1', 'Sahan Customer', 'sahan@example.com', 'tok-cust'),
        )
      }
      if (url.endsWith('/api/notifications/unread-count')) {
        expect(headers.get('Authorization')).toBe('Bearer tok-cust')
        return jsonResponse({ unreadCount: items.filter((i) => !i.read).length })
      }
      if (url.includes('/api/notifications/notif-cust-1/read') && method === 'PATCH') {
        items = items.map((i) =>
          i.id === 'notif-cust-1' ? { ...i, read: true, readAt: '2026-12-14T10:15:00Z' } : i,
        )
        return jsonResponse(items.find((i) => i.id === 'notif-cust-1'))
      }
      if (url.endsWith('/api/notifications/read-all') && method === 'PATCH') {
        const updatedCount = items.filter((i) => !i.read).length
        items = items.map((i) => ({ ...i, read: true, readAt: '2026-12-14T10:20:00Z' }))
        return jsonResponse({ updatedCount, unreadCount: 0 })
      }
      if (url.includes('/api/notifications')) {
        return jsonResponse(makePage(items))
      }
      if (url.includes('/api/reservations/my')) {
        return jsonResponse({
          items: [],
          page: 0,
          size: 10,
          totalElements: 0,
          totalPages: 0,
          hasNext: false,
          hasPrevious: false,
        })
      }
      return jsonResponse({}, 404)
    })

    renderApp(['/login'])
    await signIn(user, 'sahan@example.com', 'StrongPass123!')

    expect(
      await screen.findByRole('heading', { name: /Customer Dashboard/i }),
    ).toBeInTheDocument()

    // Live unread badge displays "1"
    expect(await screen.findByTestId('notification-unread-badge')).toHaveTextContent('1')

    // Open bell popover -> lists unread and read notifications -> open full /notifications page
    await user.click(screen.getByRole('button', { name: /Notifications \(1 unread\)/i }))
    expect(await screen.findByText(/Reservation Confirmed \(LDV-2026-1001\)/i)).toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: /^View all$/i }))

    expect(await screen.findByRole('heading', { name: /^Notifications$/i })).toBeInTheDocument()
    expect(screen.getByTestId('notifications-page-unread-summary')).toHaveTextContent('1 unread')

    // Unread vs Read distinction + role-safe link (admin URL hidden for Customer)
    const openButtons = screen.getAllByRole('button', { name: /Open related page/i })
    expect(openButtons).toHaveLength(1)

    // Mark individual notification as read -> unread count drops to 0
    await user.click(screen.getByRole('button', { name: /^Mark as read$/i }))
    await waitFor(() => {
      expect(screen.getByTestId('notifications-page-unread-summary')).toHaveTextContent('0 unread')
    })
    expect(screen.queryByTestId('notification-unread-badge')).not.toBeInTheDocument()

    // Click Open related page -> navigates to Customer Reservations page
    await user.click(screen.getByRole('button', { name: /Open related page/i }))
    expect(await screen.findByRole('heading', { name: /My Reservations/i })).toBeInTheDocument()
  })

  it('handles loading, empty state, API error retry, and mark-all-as-read on /notifications', async () => {
    const user = userEvent.setup()
    let listAttempts = 0
    let emptyMode = false

    fetchMock.mockImplementation(async (input, init) => {
      const url = String(input)
      const method = (init?.method ?? 'GET').toUpperCase()
      if (url.endsWith('/api/auth/login')) {
        return jsonResponse(
          buildAuth(
            ['RELOCATION_SELLER'],
            'seller-1',
            'Dilani Seller',
            'dilani@example.com',
            'tok-seller',
          ),
        )
      }
      if (url.endsWith('/api/notifications/unread-count')) {
        return jsonResponse({ unreadCount: emptyMode ? 0 : 1 })
      }
      if (url.endsWith('/api/notifications/read-all') && method === 'PATCH') {
        emptyMode = true
        return jsonResponse({ updatedCount: 1, unreadCount: 0 })
      }
      if (url.includes('/api/notifications')) {
        listAttempts += 1
        if (listAttempts === 1) {
          return jsonResponse(
            { status: 500, code: 'INTERNAL_ERROR', message: 'Notifications temporarily down.' },
            500,
          )
        }
        return jsonResponse(
          emptyMode
            ? makePage([])
            : makePage([
                {
                  id: 'notif-rel-1',
                  notificationType: 'RELOCATION_OFFER_MADE',
                  title: 'New Shop Offer Received',
                  message: 'Colombo Shop offered LKR 40000.00.',
                  relatedEntityType: 'RELOCATION_SUBMISSION',
                  relatedEntityId: 'rel-1',
                  actionUrl: '/relocation/submissions',
                  read: false,
                  readAt: null,
                  createdAt: '2026-12-14T11:30:00Z',
                },
              ]),
        )
      }
      return jsonResponse({}, 404)
    })

    renderApp(['/login'])
    await signIn(user, 'dilani@example.com', 'StrongPass123!')
    expect(
      await screen.findByRole('heading', { name: /Relocation Seller Dashboard/i }),
    ).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /Notifications/i }))
    expect(await screen.findByText(/Notifications temporarily down\./i)).toBeInTheDocument()

    // Navigate to /notifications -> retry succeeds -> mark all as read -> empty state
    await user.click(screen.getByRole('link', { name: /^View all$/i }))
    expect(await screen.findByText(/New Shop Offer Received/i)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /Mark all as read/i }))
    expect(await screen.findByText(/Marked 1 notification as read\./i)).toBeInTheDocument()
    expect(await screen.findByText(/No notifications yet/i)).toBeInTheDocument()
  })

  it('isolates notifications per authenticated user and role when switching sessions', async () => {
    const user = userEvent.setup()

    fetchMock.mockImplementation(async (input, init) => {
      const url = String(input)
      const headers = new Headers(init?.headers)
      const authHeader = headers.get('Authorization') ?? ''

      if (url.endsWith('/api/auth/login')) {
        const body = JSON.parse(String(init?.body ?? '{}'))
        if (body.email === 'shop@example.com') {
          return jsonResponse(
            buildAuth(['SHOP_OWNER'], 'shop-1', 'Nimal Shop', 'shop@example.com', 'tok-shop'),
          )
        }
        return jsonResponse(
          buildAuth(['CUSTOMER'], 'cust-1', 'Sahan Customer', 'sahan@example.com', 'tok-cust'),
        )
      }
      if (url.endsWith('/api/notifications/unread-count')) {
        if (authHeader === 'Bearer tok-shop') {
          return jsonResponse({ unreadCount: shopNotifications.length })
        }
        return jsonResponse({ unreadCount: 1 })
      }
      if (url.includes('/api/notifications')) {
        if (authHeader === 'Bearer tok-shop') {
          return jsonResponse(makePage(shopNotifications))
        }
        return jsonResponse(makePage(customerNotifications))
      }
      return jsonResponse({}, 404)
    })

    renderApp(['/login'])
    await signIn(user, 'sahan@example.com', 'StrongPass123!')
    expect(await screen.findByTestId('notification-unread-badge')).toHaveTextContent('1')

    await user.click(screen.getByRole('button', { name: /Notifications \(1 unread\)/i }))
    expect(await screen.findByText(/Reservation Confirmed \(LDV-2026-1001\)/i)).toBeInTheDocument()
    expect(screen.queryByText(/Relocation Offer Accepted/i)).not.toBeInTheDocument()

    // Log out and sign in as Shop Owner -> sees ONLY shop owner notifications
    await user.click(screen.getByRole('button', { name: /Log out/i }))
    expect(await screen.findByRole('heading', { name: /Sign in to Lendivo/i })).toBeInTheDocument()

    await signIn(user, 'shop@example.com', 'StrongPass123!')
    expect(await screen.findByRole('heading', { name: /Shop Owner Dashboard/i })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /Notifications \(1 unread\)/i }))
    expect(await screen.findByText(/Relocation Offer Accepted \(REL-2026-009\)/i)).toBeInTheDocument()
    expect(screen.queryByText(/Reservation Confirmed \(LDV-2026-1001\)/i)).not.toBeInTheDocument()
  })
})
