import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useNavigate } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import { AuthProvider } from '../context/AuthProvider'
import type { AuthResponse, RoleCode } from '../types/auth'
import type { ProviderOnboardingStatus, VerificationStatus } from '../types/provider'
import type { Shop, ShopLocation } from '../types/shop'

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function buildLoginResponse(roles: RoleCode[]): AuthResponse {
  return {
    accessToken: 'eyJ.shop.jwt.token',
    tokenType: 'Bearer',
    expiresInSeconds: 3600,
    user: {
      id: '77777777-7777-7777-7777-777777777777',
      fullName: 'Ruwan Bandara',
      email: 'ruwan@example.com',
      phoneNumber: '+94771234567',
      accountStatus: 'ACTIVE',
      roles,
      createdAt: '2026-12-11T10:00:00Z',
      updatedAt: '2026-12-11T10:00:00Z',
    },
  }
}

function buildProviderStatus(
  hasProfile: boolean,
  verificationStatus: VerificationStatus | null,
): ProviderOnboardingStatus {
  return {
    hasProfile,
    profileId: hasProfile ? '88888888-8888-8888-8888-888888888888' : null,
    providerType: 'SHOP_OWNER',
    verificationStatus,
    requiresVerification: true,
    eligibleToPublishListings: verificationStatus === 'APPROVED',
  }
}

function buildShop(overrides: Partial<Shop> = {}): Shop {
  return {
    id: '99999999-9999-9999-9999-999999999999',
    providerProfileId: '88888888-8888-8888-8888-888888888888',
    ownerUserId: '77777777-7777-7777-7777-777777777777',
    name: 'Colombo Gear Hub',
    description: 'Cameras and outdoor gear rentals.',
    contactPhone: '+94 11 234 5678',
    contactEmail: 'hello@gearhub.lk',
    rentalTerms: 'Valid NIC and deposit required.',
    status: 'ACTIVE',
    createdAt: '2026-12-11T10:00:00Z',
    updatedAt: '2026-12-11T10:00:00Z',
    ...overrides,
  }
}

function buildLocation(overrides: Partial<ShopLocation> = {}): ShopLocation {
  return {
    id: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
    shopId: '99999999-9999-9999-9999-999999999999',
    locationName: 'Main Colombo Branch',
    addressLine: '105 Galle Road',
    city: 'Colombo',
    district: 'Colombo',
    latitude: 6.927079,
    longitude: 79.861244,
    contactPhone: '+94 11 299 8877',
    operatingHours: 'Mon-Sat 08:30-18:00',
    primaryLocation: true,
    status: 'ACTIVE',
    createdAt: '2026-12-11T10:00:00Z',
    updatedAt: '2026-12-11T10:00:00Z',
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
  await user.type(screen.getByLabelText(/Email address/i), 'ruwan@example.com')
  await user.type(screen.getByLabelText(/^Password$/i), 'StrongPass123!')
  await user.click(screen.getByRole('button', { name: /^Sign in$/i }))
}

describe('Shop management and shop locations', () => {
  const fetchMock = vi.fn<typeof fetch>()

  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('allows an approved Shop Owner to list, create, edit, and deactivate a shop with confirmation', async () => {
    const user = userEvent.setup()
    const createdShop = buildShop()
    const updatedShop = buildShop({ name: 'Colombo Pro Gear Hub' })
    const deactivatedShop = buildShop({ name: 'Colombo Pro Gear Hub', status: 'INACTIVE' })

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['SHOP_OWNER']), 200))
      .mockResolvedValueOnce(jsonResponse(buildProviderStatus(true, 'APPROVED'), 200))
      .mockResolvedValueOnce(jsonResponse([], 200))
      .mockResolvedValueOnce(jsonResponse(createdShop, 201))
      .mockResolvedValueOnce(jsonResponse(updatedShop, 200))
      .mockResolvedValueOnce(jsonResponse(deactivatedShop, 200))

    renderApp(['/login'])
    await signIn(user)
    expect(await screen.findByRole('heading', { name: /Shop Owner Dashboard/i })).toBeInTheDocument()

    await user.click(screen.getByRole('link', { name: /^Shops$/i }))
    expect(await screen.findByText(/No rental shops yet/i)).toBeInTheDocument()

    // Open Create shop form and trigger validation
    await user.click(screen.getByRole('button', { name: /Add new shop/i }))
    await user.clear(screen.getByLabelText(/Contact number/i))
    await user.click(screen.getByRole('button', { name: /Create shop/i }))

    expect(await screen.findByText('Shop name is required.')).toBeInTheDocument()
    expect(screen.getByText('Contact phone number is required.')).toBeInTheDocument()

    // Fill valid shop fields and submit
    await user.type(screen.getByLabelText(/Shop name/i), 'Colombo Gear Hub')
    await user.type(screen.getByLabelText(/Contact number/i), '+94 11 234 5678')
    await user.type(screen.getByLabelText(/Rental terms/i), 'Valid NIC and deposit required.')
    await user.click(screen.getByRole('button', { name: /Create shop/i }))

    expect(await screen.findByText(/Shop "Colombo Gear Hub" created successfully/i)).toBeInTheDocument()

    // Edit shop
    await user.click(screen.getByRole('button', { name: /Edit shop/i }))
    const shopNameInput = screen.getByLabelText(/Shop name/i)
    await user.clear(shopNameInput)
    await user.type(shopNameInput, 'Colombo Pro Gear Hub')
    await user.click(screen.getByRole('button', { name: /Save shop changes/i }))

    expect(await screen.findByText(/Shop "Colombo Pro Gear Hub" updated successfully/i)).toBeInTheDocument()

    // Deactivate shop -> confirmation dialog shown before API call
    await user.click(screen.getByRole('button', { name: /Deactivate shop/i }))
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /Confirm deactivation/i }))

    expect(await screen.findByText(/has been deactivated/i)).toBeInTheDocument()
  })

  it('validates location inputs and coordinates, adds a branch, and handles API errors', async () => {
    const user = userEvent.setup()
    const shop = buildShop()
    const createdLocation = buildLocation()

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['SHOP_OWNER']), 200))
      .mockResolvedValueOnce(jsonResponse(buildProviderStatus(true, 'APPROVED'), 200))
      .mockResolvedValueOnce(jsonResponse([shop], 200))
      .mockResolvedValueOnce(jsonResponse([], 200))
      .mockResolvedValueOnce(
        jsonResponse(
          {
            status: 409,
            code: 'DUPLICATE_SHOP_LOCATION',
            message: 'An active location with this name already exists for this shop.',
          },
          409,
        ),
      )
      .mockResolvedValueOnce(jsonResponse(createdLocation, 201))
      .mockResolvedValueOnce(jsonResponse([createdLocation], 200))

    renderApp(['/login'])
    await signIn(user)
    expect(await screen.findByRole('heading', { name: /Shop Owner Dashboard/i })).toBeInTheDocument()

    await user.click(screen.getByRole('link', { name: /^Shops$/i }))
    expect(await screen.findByText(/No physical locations added for this shop yet/i)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /Add location/i }))

    // Enter invalid coordinates and invalid operating hours
    await user.type(screen.getByLabelText(/Branch \/ location name/i), 'Main Colombo Branch')
    await user.type(screen.getByLabelText(/^Address$/i), '105 Galle Road')
    await user.type(screen.getByLabelText(/^City$/i), 'Colombo')
    await user.type(screen.getByLabelText(/^District$/i), 'Colombo')
    await user.type(screen.getByLabelText(/Operating hours/i), 'open sometimes')
    await user.type(screen.getByLabelText(/Latitude/i), '95')
    await user.type(screen.getByLabelText(/Longitude/i), '190')
    await user.click(screen.getByRole('button', { name: /Save location/i }))

    expect(await screen.findByText('Latitude must be between -90 and 90.')).toBeInTheDocument()
    expect(screen.getByText('Longitude must be between -180 and 180.')).toBeInTheDocument()
    expect(screen.getByText(/Enter valid operating hours/i)).toBeInTheDocument()

    // Fix inputs -> first API response returns 409 duplicate error cleanly
    await user.clear(screen.getByLabelText(/Latitude/i))
    await user.type(screen.getByLabelText(/Latitude/i), '6.927079')
    await user.clear(screen.getByLabelText(/Longitude/i))
    await user.type(screen.getByLabelText(/Longitude/i), '79.861244')
    await user.clear(screen.getByLabelText(/Operating hours/i))
    await user.type(screen.getByLabelText(/Operating hours/i), 'Mon-Sat 08:30-18:00')
    await user.click(screen.getByRole('button', { name: /Save location/i }))

    expect(
      await screen.findByText(/An active branch with this location name already exists/i),
    ).toBeInTheDocument()

    // Retry -> succeeds and renders the branch card
    await user.click(screen.getByRole('button', { name: /Save location/i }))
    await waitFor(() => {
      expect(screen.getByText(/Location "Main Colombo Branch" added successfully/i)).toBeInTheDocument()
    })
    expect(screen.getByText(/105 Galle Road, Colombo, Colombo/i)).toBeInTheDocument()
    expect(screen.getByText(/Hours: Mon-Sat 08:30-18:00/i)).toBeInTheDocument()
  })

  it('blocks unapproved Shop Owners, CUSTOMERs, and unauthenticated users from shop management', async () => {
    // 1. Unauthenticated -> redirected to /login
    renderApp(['/shops'])
    expect(await screen.findByRole('heading', { name: /Sign in to Lendivo/i })).toBeInTheDocument()
    cleanup()

    // 2. Unapproved (PENDING) Shop Owner sees approval-required gate without Create Shop button
    const user = userEvent.setup()
    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['SHOP_OWNER']), 200))
      .mockResolvedValueOnce(jsonResponse(buildProviderStatus(true, 'PENDING'), 200))

    renderApp(['/login'])
    await signIn(user)
    expect(await screen.findByRole('heading', { name: /Shop Owner Dashboard/i })).toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: /^Shops$/i }))

    expect(await screen.findByRole('heading', { name: /Shop Owner approval required/i })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Add new shop/i })).not.toBeInTheDocument()
    cleanup()

    // 3. CUSTOMER does not see Shops nav link and is redirected to /forbidden on direct URL
    fetchMock.mockResolvedValueOnce(jsonResponse(buildLoginResponse(['CUSTOMER']), 200))
    renderApp(['/login'], '/shops')
    await signIn(user)
    expect(await screen.findByRole('heading', { name: /Customer Dashboard/i })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /^Shops$/i })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'GoToTarget' }))
    expect(
      await screen.findByRole('heading', { name: /You do not have permission to view this page/i }),
    ).toBeInTheDocument()
  })
})
