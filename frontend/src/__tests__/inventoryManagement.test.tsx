import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useNavigate } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import { AuthProvider } from '../context/AuthProvider'
import type { AuthResponse, RoleCode } from '../types/auth'
import type { ItemCategory, RentalItem, RentalItemImage } from '../types/catalogue'
import type { Shop, ShopLocation } from '../types/shop'

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function buildLoginResponse(roles: RoleCode[]): AuthResponse {
  return {
    accessToken: 'eyJ.inventory.jwt.token',
    tokenType: 'Bearer',
    expiresInSeconds: 3600,
    user: {
      id: '77777777-7777-7777-7777-777777777777',
      fullName: 'Nimal Perera',
      email: 'nimal@example.com',
      phoneNumber: '+94771234567',
      accountStatus: 'ACTIVE',
      roles,
      createdAt: '2026-12-11T10:00:00Z',
      updatedAt: '2026-12-11T10:00:00Z',
    },
  }
}

const SAMPLE_CATEGORIES: ItemCategory[] = [
  { id: 1, name: 'Cameras & Photography', description: 'Cameras, lenses, lighting.' },
  { id: 2, name: 'Power Tools & Hardware', description: 'Drills, saws, ladders.' },
]

function buildShop(): Shop {
  return {
    id: '99999999-9999-9999-9999-999999999999',
    providerProfileId: '88888888-8888-8888-8888-888888888888',
    ownerUserId: '77777777-7777-7777-7777-777777777777',
    name: 'Colombo Gear Hub',
    description: 'Cameras and outdoor rentals.',
    contactPhone: '+94 11 234 5678',
    contactEmail: 'hello@gearhub.lk',
    rentalTerms: 'Valid NIC required.',
    status: 'ACTIVE',
    createdAt: '2026-12-11T10:00:00Z',
    updatedAt: '2026-12-11T10:00:00Z',
  }
}

function buildLocation(): ShopLocation {
  return {
    id: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
    shopId: '99999999-9999-9999-9999-999999999999',
    locationName: 'Colombo 03 Branch',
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
  }
}

function buildItem(overrides: Partial<RentalItem> = {}): RentalItem {
  return {
    id: 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
    ownerType: 'SHOP',
    shopId: '99999999-9999-9999-9999-999999999999',
    shopName: 'Colombo Gear Hub',
    shopLocationId: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
    shopLocationName: 'Colombo 03 Branch',
    providerProfileId: null,
    locationSummary: 'Colombo 03 Branch (Colombo, Colombo)',
    categoryId: 1,
    categoryName: 'Cameras & Photography',
    name: 'Sony A7 IV Camera',
    description: 'Full-frame mirrorless camera with two batteries.',
    rentalRate: 8500,
    rentalRateUnit: 'DAILY',
    refundableDeposit: 25000,
    totalQuantity: 2,
    listingStatus: 'DRAFT',
    condition: {
      id: 'cccccccc-cccc-cccc-cccc-cccccccccccc',
      recordType: 'BASELINE',
      preExistingDamage: 'Minor tripod scuff.',
      wearAndTear: 'Light grip wear.',
      missingAccessories: null,
      specialNotes: 'Return with lens cap attached.',
      updatedAt: '2026-12-11T10:00:00Z',
    },
    images: [],
    createdAt: '2026-12-11T10:00:00Z',
    updatedAt: '2026-12-11T10:00:00Z',
    ...overrides,
  }
}

function buildImage(overrides: Partial<RentalItemImage> = {}): RentalItemImage {
  return {
    id: 'dddddddd-dddd-dddd-dddd-dddddddddddd',
    rentalItemId: 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
    originalFilename: 'camera-front.png',
    contentType: 'image/png',
    fileSize: 42500,
    sortOrder: 0,
    accessUrl: 'https://silo.local.test/presigned/rental-items/item-1/abc.png',
    uploadedAt: '2026-12-11T10:05:00Z',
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
  await user.type(screen.getByLabelText(/Email address/i), 'nimal@example.com')
  await user.type(screen.getByLabelText(/^Password$/i), 'StrongPass123!')
  await user.click(screen.getByRole('button', { name: /^Sign in$/i }))
}

describe('Rental item catalogue and provider inventory management', () => {
  const fetchMock = vi.fn<typeof fetch>()

  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('validates rental item form and lets a Shop Owner create, edit, publish, and unpublish an item', async () => {
    const user = userEvent.setup()
    const createdItem = buildItem()
    const updatedItem = buildItem({ name: 'Sony A7 IV Camera + Lens Kit', rentalRate: 12000 })
    const publishedItem = buildItem({
      name: 'Sony A7 IV Camera + Lens Kit',
      rentalRate: 12000,
      listingStatus: 'PUBLISHED',
    })
    const unpublishedItem = buildItem({
      name: 'Sony A7 IV Camera + Lens Kit',
      rentalRate: 12000,
      listingStatus: 'UNPUBLISHED',
    })

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['SHOP_OWNER']), 200))
      .mockResolvedValueOnce(jsonResponse(SAMPLE_CATEGORIES, 200))
      .mockResolvedValueOnce(jsonResponse([], 200))
      .mockResolvedValueOnce(jsonResponse([buildShop()], 200))
      .mockResolvedValueOnce(jsonResponse([buildLocation()], 200))
      .mockResolvedValueOnce(jsonResponse(createdItem, 201))
      .mockResolvedValueOnce(jsonResponse(updatedItem, 200))
      .mockResolvedValueOnce(jsonResponse(publishedItem, 200))
      .mockResolvedValueOnce(jsonResponse(unpublishedItem, 200))

    renderApp(['/login'])
    await signIn(user)
    expect(await screen.findByRole('heading', { name: /Shop Owner Dashboard/i })).toBeInTheDocument()

    await user.click(screen.getByRole('link', { name: /^Inventory$/i }))
    expect(await screen.findByText(/No rental items yet/i)).toBeInTheDocument()

    // Open Add rental item form and trigger client-side validation
    await user.click(screen.getByRole('button', { name: /Add rental item/i }))
    await user.clear(screen.getByLabelText(/Refundable deposit/i))
    await user.type(screen.getByLabelText(/Refundable deposit/i), '-100')
    await user.clear(screen.getByLabelText(/Total quantity/i))
    await user.type(screen.getByLabelText(/Total quantity/i), '0')
    await user.click(screen.getByRole('button', { name: /Create rental item/i }))

    expect(await screen.findByText('Item name is required.')).toBeInTheDocument()
    expect(screen.getByText('Description is required.')).toBeInTheDocument()
    expect(screen.getByText('Rental rate must be greater than zero.')).toBeInTheDocument()
    expect(screen.getByText('Refundable deposit cannot be negative.')).toBeInTheDocument()
    expect(screen.getByText('Total quantity must be a whole number of at least 1.')).toBeInTheDocument()

    // Fill valid fields including pre-rental condition notes
    await user.type(screen.getByLabelText(/Item name/i), 'Sony A7 IV Camera')
    await user.type(
      screen.getByLabelText(/Description/i),
      'Full-frame mirrorless camera with two batteries.',
    )
    await user.type(screen.getByLabelText(/Rental rate \(LKR\)/i), '8500')
    await user.clear(screen.getByLabelText(/Refundable deposit/i))
    await user.type(screen.getByLabelText(/Refundable deposit/i), '25000')
    await user.clear(screen.getByLabelText(/Total quantity/i))
    await user.type(screen.getByLabelText(/Total quantity/i), '2')
    await user.type(screen.getByLabelText(/Pre-existing damage/i), 'Minor tripod scuff.')
    await user.click(screen.getByRole('button', { name: /Create rental item/i }))

    expect(
      await screen.findByText(/Rental item "Sony A7 IV Camera" created as Draft/i),
    ).toBeInTheDocument()
    expect(screen.getByText('Minor tripod scuff.')).toBeInTheDocument()

    // Edit item
    await user.click(screen.getByRole('button', { name: /^Edit item$/i }))
    const nameInput = screen.getByLabelText(/Item name/i)
    await user.clear(nameInput)
    await user.type(nameInput, 'Sony A7 IV Camera + Lens Kit')
    await user.click(screen.getByRole('button', { name: /Save changes/i }))

    expect(
      await screen.findByText(/Rental item "Sony A7 IV Camera \+ Lens Kit" updated\./i),
    ).toBeInTheDocument()

    // Publish with confirmation dialog
    await user.click(screen.getByRole('button', { name: /^Publish$/i }))
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /Publish item/i }))
    expect(await screen.findByText(/is now published/i)).toBeInTheDocument()

    // Unpublish with confirmation dialog
    await user.click(screen.getByRole('button', { name: /^Unpublish$/i }))
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /Unpublish item/i }))
    expect(await screen.findByText(/has been unpublished/i)).toBeInTheDocument()
  })

  it('supports image upload validation, preview, deletion, and surfaces 403 approval errors cleanly for Individual Lenders', async () => {
    const user = userEvent.setup()
    const lenderItem = buildItem({
      ownerType: 'INDIVIDUAL_LENDER',
      shopId: null,
      shopName: null,
      shopLocationId: null,
      shopLocationName: null,
      providerProfileId: '88888888-8888-8888-8888-888888888888',
      locationSummary: 'Kandy, Kandy',
      name: 'Bosch Cordless Drill',
    })
    const uploadedImage = buildImage()

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['INDIVIDUAL_LENDER']), 200))
      .mockResolvedValueOnce(jsonResponse(SAMPLE_CATEGORIES, 200))
      .mockResolvedValueOnce(jsonResponse([lenderItem], 200))
      .mockResolvedValueOnce(jsonResponse([uploadedImage], 201))
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(
        jsonResponse(
          {
            status: 403,
            code: 'PROVIDER_NOT_APPROVED',
            message: 'Your Individual Lender profile must be approved before publishing listings.',
          },
          403,
        ),
      )

    renderApp(['/login'])
    await signIn(user)
    expect(
      await screen.findByRole('heading', { name: /Individual Lender Dashboard/i }),
    ).toBeInTheDocument()

    await user.click(screen.getByRole('link', { name: /^Inventory$/i }))
    expect(await screen.findByRole('heading', { name: /Bosch Cordless Drill/i })).toBeInTheDocument()

    // Rejects unsupported file type client-side without hitting API
    const uploadInput = document.getElementById('item-image-upload') as HTMLInputElement
    const invalidFile = new File(['hello'], 'notes.txt', { type: 'text/plain' })
    fireEvent.change(uploadInput, { target: { files: [invalidFile] } })
    expect(
      await screen.findByText(/"notes\.txt" is not a supported format/i),
    ).toBeInTheDocument()

    // Upload valid PNG photo and render preview
    const validPng = new File([new Uint8Array([0x89, 0x50, 0x4e, 0x47])], 'camera-front.png', {
      type: 'image/png',
    })
    fireEvent.change(uploadInput, { target: { files: [validPng] } })

    expect(await screen.findByText(/Uploaded 1 photo to "Bosch Cordless Drill"/i)).toBeInTheDocument()
    const previewImg = screen.getByAltText('camera-front.png') as HTMLImageElement
    expect(previewImg.src).toBe(uploadedImage.accessUrl)

    // Delete photo via confirmation dialog
    await user.click(screen.getByRole('button', { name: /^Remove$/i }))
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /Remove photo/i }))

    await waitFor(() => {
      expect(screen.getByText(/Removed photo "camera-front\.png"/i)).toBeInTheDocument()
    })
    expect(screen.queryByAltText('camera-front.png')).not.toBeInTheDocument()

    // Attempt publish when unapproved -> shows 403 error inline without logging out
    await user.click(screen.getByRole('button', { name: /^Publish$/i }))
    await user.click(screen.getByRole('button', { name: /Publish item/i }))
    expect(
      await screen.findByText(/Individual Lender profile must be approved before publishing/i),
    ).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: /Rental Inventory/i })).toBeInTheDocument()
  })

  it('blocks unauthenticated users, CUSTOMERs, and RELOCATION_SELLERs from inventory management', async () => {
    // 1. Unauthenticated -> /login
    renderApp(['/inventory'])
    expect(await screen.findByRole('heading', { name: /Sign in to Lendivo/i })).toBeInTheDocument()
    cleanup()

    // 2. CUSTOMER -> no Inventory nav link, direct URL -> /forbidden
    const user = userEvent.setup()
    fetchMock.mockResolvedValueOnce(jsonResponse(buildLoginResponse(['CUSTOMER']), 200))
    renderApp(['/login'], '/inventory')
    await signIn(user)
    expect(await screen.findByRole('heading', { name: /Customer Dashboard/i })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /^Inventory$/i })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'GoToTarget' }))
    expect(
      await screen.findByRole('heading', { name: /You do not have permission to view this page/i }),
    ).toBeInTheDocument()
    cleanup()

    // 3. RELOCATION_SELLER -> no Inventory nav link, direct URL -> /forbidden
    fetchMock.mockResolvedValueOnce(jsonResponse(buildLoginResponse(['RELOCATION_SELLER']), 200))
    renderApp(['/login'], '/inventory')
    await signIn(user)
    expect(
      await screen.findByRole('heading', { name: /Relocation Seller Dashboard/i }),
    ).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /^Inventory$/i })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'GoToTarget' }))
    expect(
      await screen.findByRole('heading', { name: /You do not have permission to view this page/i }),
    ).toBeInTheDocument()
  })
})
