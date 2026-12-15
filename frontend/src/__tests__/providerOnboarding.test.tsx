import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useNavigate } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import { AuthProvider } from '../context/AuthProvider'
import type { AuthResponse, RoleCode } from '../types/auth'
import type {
  ProviderOnboardingStatus,
  ProviderProfile,
  ProviderType,
  VerificationStatus,
} from '../types/provider'

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function buildLoginResponse(roles: RoleCode[]): AuthResponse {
  return {
    accessToken: 'eyJ.provider.jwt.token',
    tokenType: 'Bearer',
    expiresInSeconds: 3600,
    user: {
      id: '44444444-4444-4444-4444-444444444444',
      fullName: 'Kasun Perera',
      email: 'kasun@example.com',
      phoneNumber: '+94771234567',
      accountStatus: 'ACTIVE',
      roles,
      createdAt: '2026-12-11T10:00:00Z',
      updatedAt: '2026-12-11T10:00:00Z',
    },
  }
}

function buildProfile(
  providerType: ProviderType,
  verificationStatus: VerificationStatus,
  overrides: Partial<ProviderProfile> = {},
): ProviderProfile {
  return {
    id: '55555555-5555-5555-5555-555555555555',
    userId: '44444444-4444-4444-4444-444444444444',
    providerType,
    displayName: 'Kandy Tool Rentals',
    contactPersonName: providerType === 'SHOP_OWNER' ? 'Kasun Perera' : null,
    contactEmail: 'shop@kandytools.lk',
    contactPhone: '+94 81 223 4567',
    addressLine: '42 Peradeniya Road',
    city: 'Kandy',
    district: 'Kandy',
    postalCode: '20000',
    description: 'Quality rental gear.',
    nicNumber: providerType === 'INDIVIDUAL_LENDER' ? '199812345678' : null,
    verificationStatus,
    requiresVerification: providerType !== 'RELOCATION_SELLER',
    eligibleToPublishListings:
      providerType !== 'RELOCATION_SELLER' && verificationStatus === 'APPROVED',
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
  await user.type(screen.getByLabelText(/Email address/i), 'kasun@example.com')
  await user.type(screen.getByLabelText(/^Password$/i), 'StrongPass123!')
  await user.click(screen.getByRole('button', { name: /^Sign in$/i }))
}

describe('Provider onboarding and profile management', () => {
  const fetchMock = vi.fn<typeof fetch>()

  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('validates Shop Owner onboarding form, submits profile, and redirects to profile view', async () => {
    const user = userEvent.setup()
    const notOnboardedStatus: ProviderOnboardingStatus = {
      hasProfile: false,
      profileId: null,
      providerType: 'SHOP_OWNER',
      verificationStatus: null,
      requiresVerification: true,
      eligibleToPublishListings: false,
    }
    const createdProfile = buildProfile('SHOP_OWNER', 'PENDING')

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['SHOP_OWNER']), 200))
      .mockResolvedValueOnce(
        jsonResponse(
          { status: 404, code: 'PROVIDER_PROFILE_NOT_FOUND', message: 'Not found' },
          404,
        ),
      )
      .mockResolvedValueOnce(jsonResponse(notOnboardedStatus, 200))
      .mockResolvedValueOnce(jsonResponse(createdProfile, 201))
      .mockResolvedValueOnce(jsonResponse(createdProfile, 200))

    renderApp(['/login'])
    await signIn(user)
    expect(await screen.findByRole('heading', { name: /Shop Owner Dashboard/i })).toBeInTheDocument()

    // Click Provider Profile link -> 404 redirects to onboarding
    await user.click(screen.getByRole('link', { name: /^Provider Profile$/i }))
    expect(
      await screen.findByRole('heading', { name: /Complete your Shop Owner profile/i }),
    ).toBeInTheDocument()

    // Shop Owner should NOT see NIC input
    expect(screen.queryByLabelText(/NIC number/i)).not.toBeInTheDocument()

    // Clear prefilled contact person and submit to trigger client-side validation
    await user.clear(await screen.findByLabelText(/Contact person name/i))
    await user.click(screen.getByRole('button', { name: /Submit profile for review/i }))

    expect(await screen.findByText('Shop or business name is required.')).toBeInTheDocument()
    expect(screen.getByText('Contact person name is required for shop owners.')).toBeInTheDocument()
    expect(screen.getByText('Address is required.')).toBeInTheDocument()

    // Fill valid shop details and submit
    await user.type(screen.getByLabelText(/Shop \/ business name/i), 'Kandy Tool Rentals')
    await user.type(screen.getByLabelText(/Contact person name/i), 'Kasun Perera')
    await user.type(screen.getByLabelText(/^Address$/i), '42 Peradeniya Road')
    await user.type(screen.getByLabelText(/^City$/i), 'Kandy')
    await user.type(screen.getByLabelText(/^District$/i), 'Kandy')
    await user.type(screen.getByLabelText(/Postal code/i), '20000')
    await user.click(screen.getByRole('button', { name: /Submit profile for review/i }))

    // Redirected to profile page with Pending review status
    expect(await screen.findByRole('heading', { name: /Kandy Tool Rentals/i })).toBeInTheDocument()
    expect(screen.getByText('Pending review')).toBeInTheDocument()
    expect(screen.getByText(/Provider profile created successfully/i)).toBeInTheDocument()

    // Verify POST body did not send verificationStatus or userId
    const postCall = fetchMock.mock.calls.find(
      ([url, init]) =>
        String(url).endsWith('/api/providers/profile') && init?.method === 'POST',
    )
    expect(postCall).toBeDefined()
    const sentBody = JSON.parse(String(postCall?.[1]?.body))
    expect(sentBody.providerType).toBe('SHOP_OWNER')
    expect(sentBody.verificationStatus).toBeUndefined()
    expect(sentBody.userId).toBeUndefined()
  })

  it('enforces Individual Lender NIC format validation and handles API error on submit', async () => {
    const user = userEvent.setup()
    const notOnboarded: ProviderOnboardingStatus = {
      hasProfile: false,
      profileId: null,
      providerType: 'INDIVIDUAL_LENDER',
      verificationStatus: null,
      requiresVerification: true,
      eligibleToPublishListings: false,
    }

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['INDIVIDUAL_LENDER']), 200))
      .mockResolvedValueOnce(jsonResponse(notOnboarded, 200))
      .mockResolvedValueOnce(
        jsonResponse(
          {
            status: 409,
            code: 'DUPLICATE_PROVIDER_PROFILE',
            message: 'A provider profile already exists for this account and provider type.',
          },
          409,
        ),
      )

    renderApp(['/login'], '/provider/onboarding')
    await signIn(user)
    expect(
      await screen.findByRole('heading', { name: /Individual Lender Dashboard/i }),
    ).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'GoToTarget' }))
    expect(
      await screen.findByRole('heading', { name: /Complete your Individual Lender profile/i }),
    ).toBeInTheDocument()

    // Individual lender sees NIC field and non-government-verification disclaimer
    expect(screen.getByText(/not government identity verification/i)).toBeInTheDocument()

    await user.type(screen.getByLabelText(/Display name/i), 'Kasun Camera Rentals')
    await user.type(screen.getByLabelText(/^Address$/i), '14 Lake Road')
    await user.type(screen.getByLabelText(/^City$/i), 'Colombo')
    await user.type(screen.getByLabelText(/^District$/i), 'Colombo')
    await user.type(screen.getByLabelText(/NIC number/i), 'BAD-NIC')
    await user.click(screen.getByRole('button', { name: /Submit profile for review/i }))

    expect(
      await screen.findByText(/Enter a valid Sri Lankan NIC format/i),
    ).toBeInTheDocument()

    // Fix NIC format -> triggers API call -> 409 error rendered cleanly
    await user.clear(screen.getByLabelText(/NIC number/i))
    await user.type(screen.getByLabelText(/NIC number/i), '199812345678')
    await user.click(screen.getByRole('button', { name: /Submit profile for review/i }))

    expect(
      await screen.findByText(/A provider profile already exists for this account/i),
    ).toBeInTheDocument()
  })

  it('displays existing profile, supports editing permitted fields, and shows verification statuses', async () => {
    const user = userEvent.setup()
    const rejectedProfile = buildProfile('SHOP_OWNER', 'REJECTED')
    const updatedProfile = buildProfile('SHOP_OWNER', 'REJECTED', {
      displayName: 'Kandy Pro Gear Rentals',
      city: 'Peradeniya',
    })

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['SHOP_OWNER']), 200))
      .mockResolvedValueOnce(jsonResponse(rejectedProfile, 200))
      .mockResolvedValueOnce(jsonResponse(updatedProfile, 200))

    renderApp(['/login'])
    await signIn(user)
    expect(await screen.findByRole('heading', { name: /Shop Owner Dashboard/i })).toBeInTheDocument()

    await user.click(screen.getByRole('link', { name: /^Provider Profile$/i }))
    expect(await screen.findByRole('heading', { name: /Kandy Tool Rentals/i })).toBeInTheDocument()
    expect(screen.getByText('Rejected')).toBeInTheDocument()
    expect(screen.getByText(/Additional attention needed/i)).toBeInTheDocument()

    // Enter edit mode: providerType and verificationStatus must not be editable inputs
    await user.click(screen.getByRole('button', { name: /Edit profile/i }))
    expect(screen.queryByLabelText(/Verification status/i)).not.toBeInTheDocument()
    expect(screen.queryByRole('combobox', { name: /Provider type/i })).not.toBeInTheDocument()

    const displayNameInput = screen.getByLabelText(/Shop \/ business name/i)
    await user.clear(displayNameInput)
    await user.type(displayNameInput, 'Kandy Pro Gear Rentals')
    const cityInput = screen.getByLabelText(/^City$/i)
    await user.clear(cityInput)
    await user.type(cityInput, 'Peradeniya')
    await user.click(screen.getByRole('button', { name: /Save changes/i }))

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: /Kandy Pro Gear Rentals/i })).toBeInTheDocument()
    })
    expect(screen.getByText(/Provider profile updated successfully/i)).toBeInTheDocument()
    expect(screen.getByText(/Peradeniya, Kandy/i)).toBeInTheDocument()
  })

  it('shows NOT_REQUIRED onboarding completion state for Relocation Seller', async () => {
    const user = userEvent.setup()
    const sellerProfile = buildProfile('RELOCATION_SELLER', 'NOT_REQUIRED', {
      displayName: 'Galle Home Relocation',
      contactPersonName: null,
    })

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['RELOCATION_SELLER']), 200))
      .mockResolvedValueOnce(jsonResponse(sellerProfile, 200))

    renderApp(['/login'])
    await signIn(user)
    expect(
      await screen.findByRole('heading', { name: /Relocation Seller Dashboard/i }),
    ).toBeInTheDocument()

    await user.click(screen.getByRole('link', { name: /^Provider Profile$/i }))
    expect(
      await screen.findByRole('heading', { name: /Galle Home Relocation/i }),
    ).toBeInTheDocument()
    expect(screen.getByText('Onboarding complete')).toBeInTheDocument()
    expect(screen.getByText(/No administrator approval required/i)).toBeInTheDocument()
  })

  it('blocks CUSTOMER and unauthenticated users from provider onboarding and profile routes', async () => {
    // 1. Unauthenticated -> redirected to login
    renderApp(['/provider/onboarding'])
    expect(await screen.findByRole('heading', { name: /Sign in to Lendivo/i })).toBeInTheDocument()
    cleanup()

    // 2. Authenticated CUSTOMER -> no Provider Profile nav link, direct URL redirected to /forbidden
    const user = userEvent.setup()
    fetchMock.mockResolvedValueOnce(jsonResponse(buildLoginResponse(['CUSTOMER']), 200))

    renderApp(['/login'], '/provider/profile')
    await signIn(user)
    expect(await screen.findByRole('heading', { name: /Customer Dashboard/i })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Provider Profile/i })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'GoToTarget' }))
    expect(
      await screen.findByRole('heading', { name: /You do not have permission to view this page/i }),
    ).toBeInTheDocument()
  })
})
