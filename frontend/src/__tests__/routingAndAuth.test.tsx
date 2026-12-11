import { act, fireEvent, render, screen } from '@testing-library/react'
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

function buildAuthResponse(roles: RoleCode[], expiresInSeconds = 3600): AuthResponse {
  return {
    accessToken: 'eyJ.synthetic.jwt.token',
    tokenType: 'Bearer',
    expiresInSeconds,
    user: {
      id: '33333333-3333-3333-3333-333333333333',
      fullName: 'Dinithi Fernando',
      email: 'dinithi@example.com',
      phoneNumber: null,
      accountStatus: 'ACTIVE',
      roles,
      createdAt: '2026-12-11T10:00:00Z',
      updatedAt: '2026-12-11T10:00:00Z',
    },
  }
}

function RouteNavigatorHelper() {
  const navigate = useNavigate()
  return (
    <button type="button" onClick={() => navigate('/dashboard/admin')}>
      Attempt Admin URL
    </button>
  )
}

function renderApp(initialEntries: string[], withNavigatorHelper = false) {
  return render(
    <MemoryRouter initialEntries={initialEntries}>
      <AuthProvider>
        <App />
        {withNavigatorHelper && <RouteNavigatorHelper />}
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('Protected routes, role authorization, logout, and token expiry', () => {
  const fetchMock = vi.fn<typeof fetch>()

  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
    window.localStorage.clear()
    window.sessionStorage.clear()
  })

  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
  })

  it('redirects unauthenticated users accessing a protected route to login', async () => {
    renderApp(['/dashboard/admin'])

    expect(
      await screen.findByRole('heading', { name: /Sign in to Lendivo/i }),
    ).toBeInTheDocument()
  })

  it('enforces role-restricted routes, shows Forbidden without logging out, and renders role-aware nav', async () => {
    const user = userEvent.setup()
    fetchMock.mockResolvedValueOnce(jsonResponse(buildAuthResponse(['CUSTOMER'], 3600), 200))

    renderApp(['/login'], true)

    await user.type(screen.getByLabelText(/Email address/i), 'dinithi@example.com')
    await user.type(screen.getByLabelText(/^Password$/i), 'StrongPass123!')
    await user.click(screen.getByRole('button', { name: /^Sign in$/i }))

    expect(
      await screen.findByRole('heading', { name: /Customer Dashboard/i }),
    ).toBeInTheDocument()

    // Role-aware navigation shows only Customer Dashboard
    expect(screen.getByRole('link', { name: /Customer Dashboard/i })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Admin Dashboard/i })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Shop Owner Dashboard/i })).not.toBeInTheDocument()

    // Manually navigating to /dashboard/admin redirects to Forbidden while keeping user signed in
    await user.click(screen.getByRole('button', { name: /Attempt Admin URL/i }))
    expect(
      await screen.findByRole('heading', { name: /You do not have permission to view this page/i }),
    ).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Log out/i })).toBeInTheDocument()

    // Return to Customer Dashboard -> still authenticated
    await user.click(screen.getByRole('link', { name: /Return to my dashboard/i }))
    expect(
      await screen.findByRole('heading', { name: /Customer Dashboard/i }),
    ).toBeInTheDocument()

    // A 403 response from a protected API must NOT log the user out
    fetchMock.mockResolvedValueOnce(
      jsonResponse(
        {
          status: 403,
          error: 'FORBIDDEN',
          code: 'ACCESS_DENIED',
          message: 'You do not have permission to access this resource.',
        },
        403,
      ),
    )
    await user.click(screen.getByRole('button', { name: /Check Customer API access/i }))
    expect(
      await screen.findByText(/You do not have permission to access this resource/i),
    ).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: /Customer Dashboard/i })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Log out/i })).toBeInTheDocument()
  })

  it('clears authentication state and returns to login on logout or 401 response', async () => {
    const user = userEvent.setup()
    fetchMock.mockResolvedValueOnce(jsonResponse(buildAuthResponse(['INDIVIDUAL_LENDER'], 3600), 200))

    renderApp(['/login'])

    await user.type(screen.getByLabelText(/Email address/i), 'dinithi@example.com')
    await user.type(screen.getByLabelText(/^Password$/i), 'StrongPass123!')
    await user.click(screen.getByRole('button', { name: /^Sign in$/i }))

    expect(
      await screen.findByRole('heading', { name: /Individual Lender Dashboard/i }),
    ).toBeInTheDocument()

    // Clicking Log out clears session and returns to login
    await user.click(screen.getByRole('button', { name: /Log out/i }))
    expect(
      await screen.findByRole('heading', { name: /Sign in to Lendivo/i }),
    ).toBeInTheDocument()
    expect(screen.getByText(/You have been signed out/i)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Log out/i })).not.toBeInTheDocument()

    // Sign in again and simulate 401 from /api/auth/me -> clears session and redirects to login
    fetchMock.mockResolvedValueOnce(jsonResponse(buildAuthResponse(['INDIVIDUAL_LENDER'], 3600), 200))
    await user.type(screen.getByLabelText(/Email address/i), 'dinithi@example.com')
    await user.type(screen.getByLabelText(/^Password$/i), 'StrongPass123!')
    await user.click(screen.getByRole('button', { name: /^Sign in$/i }))
    expect(
      await screen.findByRole('heading', { name: /Individual Lender Dashboard/i }),
    ).toBeInTheDocument()

    fetchMock.mockResolvedValueOnce(
      jsonResponse(
        {
          status: 401,
          error: 'UNAUTHORIZED',
          code: 'TOKEN_EXPIRED',
          message: 'Authentication token has expired.',
        },
        401,
      ),
    )
    await user.click(screen.getByRole('button', { name: /Verify session/i }))

    expect(
      await screen.findByRole('heading', { name: /Sign in to Lendivo/i }),
    ).toBeInTheDocument()
    expect(
      screen.getByText(/Your session has expired\. Please sign in again\./i),
    ).toBeInTheDocument()
  })

  it('automatically clears authentication state when JWT expiresInSeconds elapses', async () => {
    vi.useFakeTimers()
    fetchMock.mockResolvedValueOnce(jsonResponse(buildAuthResponse(['RELOCATION_SELLER'], 5), 200))

    renderApp(['/login'])

    fireEvent.change(screen.getByLabelText(/Email address/i), {
      target: { value: 'dinithi@example.com' },
    })
    fireEvent.change(screen.getByLabelText(/^Password$/i), {
      target: { value: 'StrongPass123!' },
    })
    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: /^Sign in$/i }))
      await Promise.resolve()
    })

    expect(
      screen.getByRole('heading', { name: /Relocation Seller Dashboard/i }),
    ).toBeInTheDocument()

    // Advance clock past the 5-second token expiry
    await act(async () => {
      vi.advanceTimersByTime(5_100)
    })

    expect(screen.getByRole('heading', { name: /Sign in to Lendivo/i })).toBeInTheDocument()
    expect(
      screen.getByText(/Your session has expired\. Please sign in again\./i),
    ).toBeInTheDocument()
  })
})
