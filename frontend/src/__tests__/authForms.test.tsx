import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import { AuthProvider } from '../context/AuthProvider'
import type { AuthResponse, UserProfile } from '../types/auth'

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function renderApp(initialEntries: string[]) {
  return render(
    <MemoryRouter initialEntries={initialEntries}>
      <AuthProvider>
        <App />
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('Registration and Login forms', () => {
  const fetchMock = vi.fn<typeof fetch>()

  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
    window.localStorage.clear()
    window.sessionStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('validates registration fields client-side and never offers ADMIN as a public role', async () => {
    const user = userEvent.setup()
    renderApp(['/register'])

    // Verify all 4 public roles exist and ADMIN is absent
    expect(screen.getByRole('radio', { name: /Customer/i })).toBeInTheDocument()
    expect(screen.getByRole('radio', { name: /Shop Owner/i })).toBeInTheDocument()
    expect(screen.getByRole('radio', { name: /Individual Lender/i })).toBeInTheDocument()
    expect(screen.getByRole('radio', { name: /Relocation Seller/i })).toBeInTheDocument()
    expect(screen.queryByRole('radio', { name: /Admin/i })).not.toBeInTheDocument()

    await user.type(screen.getByLabelText(/Email address/i), 'invalid-email')
    await user.type(screen.getByLabelText(/^Password$/i), 'short')
    await user.click(screen.getByRole('button', { name: /Create account/i }))

    expect(await screen.findByText('Full name is required.')).toBeInTheDocument()
    expect(screen.getByText('Enter a valid email address.')).toBeInTheDocument()
    expect(screen.getByText('Password must be between 8 and 72 characters.')).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('submits valid registration and redirects to login with confirmation', async () => {
    const user = userEvent.setup()
    const createdUser: UserProfile = {
      id: '11111111-1111-1111-1111-111111111111',
      fullName: 'Kavindi Silva',
      email: 'kavindi@example.com',
      phoneNumber: '+94771234567',
      accountStatus: 'ACTIVE',
      roles: ['SHOP_OWNER'],
      createdAt: '2026-12-11T10:00:00Z',
      updatedAt: '2026-12-11T10:00:00Z',
    }
    fetchMock.mockResolvedValueOnce(jsonResponse(createdUser, 201))

    renderApp(['/register'])

    await user.type(screen.getByLabelText(/Full name/i), 'Kavindi Silva')
    await user.type(screen.getByLabelText(/Email address/i), 'kavindi@example.com')
    await user.type(screen.getByLabelText(/^Password$/i), 'StrongPass123!')
    await user.type(screen.getByLabelText(/Phone number/i), '+94771234567')
    await user.click(screen.getByRole('radio', { name: /Shop Owner/i }))
    await user.click(screen.getByRole('button', { name: /Create account/i }))

    expect(
      await screen.findByText(/Account created successfully/i),
    ).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: /Sign in to Lendivo/i })).toBeInTheDocument()
    expect(screen.getByLabelText(/Email address/i)).toHaveValue('kavindi@example.com')

    expect(fetchMock).toHaveBeenCalledTimes(1)
    const [requestUrl, requestInit] = fetchMock.mock.calls[0]
    expect(requestUrl).toBe('http://localhost:8080/api/auth/register')
    expect(JSON.parse(String(requestInit?.body))).toEqual({
      fullName: 'Kavindi Silva',
      email: 'kavindi@example.com',
      password: 'StrongPass123!',
      phoneNumber: '+94771234567',
      role: 'SHOP_OWNER',
    })
  })

  it('displays user-friendly message on duplicate email registration', async () => {
    const user = userEvent.setup()
    fetchMock.mockResolvedValueOnce(
      jsonResponse(
        {
          status: 409,
          error: 'CONFLICT',
          code: 'DUPLICATE_EMAIL',
          message: 'An account with this email address already exists.',
        },
        409,
      ),
    )

    renderApp(['/register'])

    await user.type(screen.getByLabelText(/Full name/i), 'Duplicate User')
    await user.type(screen.getByLabelText(/Email address/i), 'existing@example.com')
    await user.type(screen.getByLabelText(/^Password$/i), 'StrongPass123!')
    await user.click(screen.getByRole('button', { name: /Create account/i }))

    expect(
      await screen.findByText(/An account with this email address already exists/i),
    ).toBeInTheDocument()
  })

  it('logs in successfully, keeps token strictly in memory, and redirects to role dashboard', async () => {
    const user = userEvent.setup()
    const authResponse: AuthResponse = {
      accessToken: 'eyJ.fake.token',
      tokenType: 'Bearer',
      expiresInSeconds: 3600,
      user: {
        id: '22222222-2222-2222-2222-222222222222',
        fullName: 'Nimal Perera',
        email: 'nimal@example.com',
        phoneNumber: null,
        accountStatus: 'ACTIVE',
        roles: ['SHOP_OWNER'],
        createdAt: '2026-12-11T10:00:00Z',
        updatedAt: '2026-12-11T10:00:00Z',
      },
    }
    fetchMock.mockResolvedValueOnce(jsonResponse(authResponse, 200))

    renderApp(['/login'])

    const passwordInput = screen.getByLabelText(/^Password$/i)
    expect(passwordInput).toHaveAttribute('type', 'password')
    await user.click(screen.getByRole('button', { name: /Show password/i }))
    expect(passwordInput).toHaveAttribute('type', 'text')

    await user.type(screen.getByLabelText(/Email address/i), 'nimal@example.com')
    await user.type(passwordInput, 'StrongPass123!')
    await user.click(screen.getByRole('button', { name: /^Sign in$/i }))

    expect(
      await screen.findByRole('heading', { name: /Shop Owner Dashboard/i }),
    ).toBeInTheDocument()

    // Confirm zero token persistence in browser storage
    expect(window.localStorage.length).toBe(0)
    expect(window.sessionStorage.length).toBe(0)
  })

  it('handles invalid credentials and network errors cleanly on login', async () => {
    const user = userEvent.setup()
    fetchMock.mockResolvedValueOnce(
      jsonResponse(
        {
          status: 401,
          error: 'UNAUTHORIZED',
          code: 'INVALID_CREDENTIALS',
          message: 'Invalid email or password.',
        },
        401,
      ),
    )

    renderApp(['/login'])

    await user.type(screen.getByLabelText(/Email address/i), 'wrong@example.com')
    await user.type(screen.getByLabelText(/^Password$/i), 'WrongPass123!')
    await user.click(screen.getByRole('button', { name: /^Sign in$/i }))

    expect(
      await screen.findByText(/Invalid email address or password/i),
    ).toBeInTheDocument()

    // Now simulate a network failure
    fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'))
    await user.click(screen.getByRole('button', { name: /^Sign in$/i }))

    await waitFor(() => {
      expect(screen.getByText(/Unable to reach the Lendivo server/i)).toBeInTheDocument()
    })
  })
})
