import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useNavigate } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import { AuthProvider } from '../context/AuthProvider'
import type { AuthResponse, RoleCode } from '../types/auth'
import type { ItemCategory, RentalItem } from '../types/catalogue'
import type {
  InventoryConversionResult,
  ParticipatingShop,
  RelocationSubmissionDetail,
  RelocationSubmissionSummary,
} from '../types/relocation'

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function buildLoginResponse(roles: RoleCode[]): AuthResponse {
  return {
    accessToken: 'in-memory-relocation-jwt',
    tokenType: 'Bearer',
    expiresInSeconds: 3600,
    user: {
      id: roles.includes('RELOCATION_SELLER') ? 'seller-1' : 'shop-owner-1',
      fullName: roles.includes('RELOCATION_SELLER') ? 'Kavindi Silva' : 'Shop Manager',
      email: 'user@lendivo.lk',
      phoneNumber: '+94771234567',
      accountStatus: 'ACTIVE',
      roles,
      createdAt: '2026-12-13T08:00:00Z',
      updatedAt: '2026-12-13T08:00:00Z',
    },
  }
}

const sampleShops: ParticipatingShop[] = [
  {
    shopId: 'shop-1',
    shopName: 'Colombo Relocations Shop',
    description: 'Participating shop',
    city: 'Colombo',
    district: 'Colombo',
    contactPhone: '+94112345678',
  },
]

const sampleCategories: ItemCategory[] = [
  { id: 1, name: 'Home Appliances', description: 'Household appliances' },
]

function buildSummary(
  overrides: Partial<RelocationSubmissionSummary> = {},
): RelocationSubmissionSummary {
  return {
    id: 'sub-1',
    submissionReference: 'REL-20261213-ABCD1234',
    assignedShopId: 'shop-1',
    assignedShopName: 'Colombo Relocations Shop',
    categoryId: 1,
    categoryName: 'Home Appliances',
    itemTitle: 'LG Inverter Refrigerator',
    itemCondition: 'LIKE_NEW',
    expectedSellingPrice: 45000,
    currency: 'LKR',
    collectionCity: 'Colombo',
    sellerName: 'Kavindi Silva',
    status: 'SUBMITTED',
    imageCount: 1,
    convertedRentalItemId: null,
    createdAt: '2026-12-13T09:00:00Z',
    updatedAt: '2026-12-13T09:00:00Z',
    ...overrides,
  }
}

function buildDetail(
  overrides: Partial<RelocationSubmissionDetail> = {},
): RelocationSubmissionDetail {
  return {
    id: 'sub-1',
    submissionReference: 'REL-20261213-ABCD1234',
    sellerUserId: 'seller-1',
    sellerName: 'Kavindi Silva',
    assignedShopId: 'shop-1',
    assignedShopName: 'Colombo Relocations Shop',
    categoryId: 1,
    categoryName: 'Home Appliances',
    itemTitle: 'LG Inverter Refrigerator',
    itemDescription: 'Well maintained 310L refrigerator.',
    brandOrModel: 'LG 310L',
    itemCondition: 'LIKE_NEW',
    existingDefects: 'Minor side scratch',
    conditionNotes: 'Works perfectly',
    expectedSellingPrice: 45000,
    currency: 'LKR',
    contactName: 'Kavindi Silva',
    contactPhone: '+94771234567',
    preferredContactMethod: 'PHONE',
    collectionAddress: '14 Barnes Place',
    collectionCity: 'Colombo',
    collectionInstructions: 'Weekdays after 5 PM',
    additionalNotes: null,
    latestInfoRequest: null,
    latestSellerResponse: null,
    status: 'SUBMITTED',
    sellerEditable: true,
    withdrawable: true,
    convertibleToInventory: false,
    convertedRentalItemId: null,
    convertedRentalItemName: null,
    convertedByUserId: null,
    convertedByName: null,
    convertedAt: null,
    createdAt: '2026-12-13T09:00:00Z',
    updatedAt: '2026-12-13T09:00:00Z',
    images: [],
    offers: [],
    decisions: [],
    statusHistory: [
      {
        id: 'h-1',
        previousStatus: null,
        newStatus: 'SUBMITTED',
        changedByUserId: 'seller-1',
        changedByName: 'Kavindi Silva',
        note: 'Submission created.',
        changedAt: '2026-12-13T09:00:00Z',
      },
    ],
    ...overrides,
  }
}

function TargetJumpButton({ to }: { to: string }) {
  const navigate = useNavigate()
  return (
    <button type="button" onClick={() => navigate(to)}>
      GoToTarget
    </button>
  )
}

function renderApp(initialEntries: string[], jumpTarget?: string) {
  return render(
    <MemoryRouter initialEntries={initialEntries}>
      <AuthProvider>
        <App />
        {jumpTarget && <TargetJumpButton to={jumpTarget} />}
      </AuthProvider>
    </MemoryRouter>,
  )
}

async function signIn(user: ReturnType<typeof userEvent.setup>) {
  await user.type(screen.getByLabelText(/Email address/i), 'user@lendivo.lk')
  await user.type(screen.getByLabelText(/^Password$/i), 'Password123!')
  await user.click(screen.getByRole('button', { name: /^Sign in$/i }))
}

describe('Relocation sell-to-shop workflow (seller & shop owner)', () => {
  let fetchMock: ReturnType<typeof vi.fn>

  beforeEach(() => {
    fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)
    if (!URL.createObjectURL) {
      URL.createObjectURL = vi.fn(() => 'blob:preview-url')
    }
    if (!URL.revokeObjectURL) {
      URL.revokeObjectURL = vi.fn()
    }
  })

  afterEach(() => {
    cleanup()
    vi.unstubAllGlobals()
  })

  it('validates submission form, previews images, submits item, responds to info request, and accepts an offer as Relocation Seller', async () => {
    const user = userEvent.setup()
    const created = buildDetail()
    const infoReqDetail = buildDetail({
      status: 'MORE_INFORMATION_REQUIRED',
      latestInfoRequest: 'Please confirm warranty status',
    })
    const infoProvidedDetail = buildDetail({
      status: 'INFORMATION_PROVIDED',
      latestSellerResponse: 'Under 2-year LG warranty',
    })
    const offerDetail = buildDetail({
      status: 'OFFER_MADE',
      offers: [
        {
          id: 'offer-1',
          shopId: 'shop-1',
          shopName: 'Colombo Relocations Shop',
          offeredByUserId: 'shop-owner-1',
          offeredByName: 'Shop Manager',
          offerAmount: 40000,
          currency: 'LKR',
          offerNotes: 'Pickup included',
          status: 'PENDING',
          expiresAt: null,
          respondedByUserId: null,
          respondedByName: null,
          responseNote: null,
          respondedAt: null,
          createdAt: '2026-12-13T10:00:00Z',
        },
      ],
    })
    const acceptedDetail = buildDetail({
      status: 'OFFER_ACCEPTED',
      withdrawable: false,
      offers: [{ ...offerDetail.offers[0], status: 'ACCEPTED' }],
    })

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['RELOCATION_SELLER']), 200))
      .mockResolvedValueOnce(jsonResponse(sampleShops, 200))
      .mockResolvedValueOnce(jsonResponse(sampleCategories, 200))
      .mockResolvedValueOnce(jsonResponse([], 200))
      // Create submission + upload image + refresh workspace
      .mockResolvedValueOnce(jsonResponse(created, 201))
      .mockResolvedValueOnce(
        jsonResponse(
          [
            {
              id: 'img-1',
              originalFilename: 'fridge.png',
              contentType: 'image/png',
              fileSizeBytes: 1200,
              sortOrder: 0,
              accessUrl: 'https://silo.test/fridge.png',
              uploadedAt: '2026-12-13T09:01:00Z',
            },
          ],
          201,
        ),
      )
      .mockResolvedValueOnce(jsonResponse(sampleShops, 200))
      .mockResolvedValueOnce(jsonResponse(sampleCategories, 200))
      .mockResolvedValueOnce(jsonResponse([buildSummary({ status: 'MORE_INFORMATION_REQUIRED' })], 200))
      // View detail (MORE_INFORMATION_REQUIRED) -> respond info -> refresh
      .mockResolvedValueOnce(jsonResponse(infoReqDetail, 200))
      .mockResolvedValueOnce(jsonResponse(infoProvidedDetail, 200))
      .mockResolvedValueOnce(jsonResponse(sampleShops, 200))
      .mockResolvedValueOnce(jsonResponse(sampleCategories, 200))
      .mockResolvedValueOnce(jsonResponse([buildSummary({ status: 'OFFER_MADE' })], 200))
      // View detail (OFFER_MADE) -> accept offer -> refresh
      .mockResolvedValueOnce(jsonResponse(offerDetail, 200))
      .mockResolvedValueOnce(jsonResponse(acceptedDetail, 200))
      .mockResolvedValueOnce(jsonResponse(sampleShops, 200))
      .mockResolvedValueOnce(jsonResponse(sampleCategories, 200))
      .mockResolvedValueOnce(jsonResponse([buildSummary({ status: 'OFFER_ACCEPTED' })], 200))

    renderApp(['/login'])
    await signIn(user)
    await screen.findByRole('heading', { name: /Relocation Seller Dashboard/i })
    await user.click(screen.getByRole('link', { name: /^Sell to Shops$/i }))

    expect(
      await screen.findByRole('heading', { name: /Sell Household Items to Participating Shops/i }),
    ).toBeInTheDocument()

    // Trigger client-side validation for missing required fields
    await user.click(screen.getByRole('button', { name: /Submit item for shop review/i }))
    expect(await screen.findByText('Item title is required.')).toBeInTheDocument()
    expect(screen.getByText('Collection address is required.')).toBeInTheDocument()

    // Fill form + select image file and check preview
    await user.type(screen.getByLabelText(/Item title/i), 'LG Inverter Refrigerator')
    await user.type(screen.getByLabelText(/Item description/i), 'Well maintained 310L refrigerator.')
    await user.type(screen.getByLabelText(/Expected selling price/i), '45000')
    await user.type(screen.getByLabelText(/Collection city/i), 'Colombo')
    await user.type(screen.getByLabelText(/Collection address/i), '14 Barnes Place')

    const file = new File(['png-bytes'], 'fridge.png', { type: 'image/png' })
    await user.upload(screen.getByLabelText(/Item photographs/i), file)
    expect(screen.getByAltText('Preview fridge.png')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /Submit item for shop review/i }))
    expect(await screen.findByText(/REL-20261213-ABCD1234 created/i)).toBeInTheDocument()

    // Respond to shop's additional info request
    await user.click(screen.getByRole('button', { name: /View details/i }))
    expect(await screen.findByText(/Please confirm warranty status/i)).toBeInTheDocument()
    await user.type(screen.getByLabelText(/Your response/i), 'Under 2-year LG warranty')
    await user.click(screen.getByRole('button', { name: /Send additional information/i }))
    expect(await screen.findByText(/Additional information sent to the shop/i)).toBeInTheDocument()

    // Open OFFER_MADE detail and accept offer
    await user.click(screen.getByRole('button', { name: /View details/i }))
    expect(await screen.findByText(/Pickup included/i)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /Accept offer/i }))
    expect(
      await screen.findByText(/Offer accepted\. Awaiting final shop acquisition confirmation/i),
    ).toBeInTheDocument()
  })

  it('lets a Shop Owner review submissions, validate offers, confirm acceptance, and convert SHOP_ACCEPTED item to DRAFT inventory', async () => {
    const user = userEvent.setup()
    const submittedDetail = buildDetail({ status: 'SUBMITTED' })
    const underReviewDetail = buildDetail({ status: 'UNDER_REVIEW' })
    const offerMadeDetail = buildDetail({ status: 'OFFER_MADE' })
    const shopAcceptedDetail = buildDetail({
      status: 'SHOP_ACCEPTED',
      convertibleToInventory: true,
    })
    const convertedDetail = buildDetail({
      status: 'COMPLETED',
      convertibleToInventory: false,
      convertedRentalItemId: 'item-99',
      convertedRentalItemName: 'LG Inverter Refrigerator',
      convertedByName: 'Shop Manager',
    })
    const conversionResult: InventoryConversionResult = {
      submission: convertedDetail,
      createdRentalItem: {
        id: 'item-99',
        ownerType: 'SHOP',
        shopId: 'shop-1',
        shopName: 'Colombo Relocations Shop',
        shopLocationId: null,
        shopLocationName: null,
        locationSummary: 'Colombo, Colombo',
        providerProfileId: 'prof-1',
        providerDisplayName: 'Colombo Relocations Shop',
        categoryId: 1,
        categoryName: 'Home Appliances',
        name: 'LG Inverter Refrigerator',
        description: 'Well maintained 310L refrigerator.',
        rentalRate: 2500,
        rentalRateUnit: 'DAILY',
        refundableDeposit: 5000,
        totalQuantity: 1,
        listingStatus: 'DRAFT',
        condition: null,
        images: [],
        createdAt: '2026-12-13T11:00:00Z',
        updatedAt: '2026-12-13T11:00:00Z',
      } as RentalItem,
    }

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['SHOP_OWNER']), 200))
      .mockResolvedValueOnce(jsonResponse([buildSummary()], 200))
      // Open detail (SUBMITTED) -> Start review -> refresh
      .mockResolvedValueOnce(jsonResponse(submittedDetail, 200))
      .mockResolvedValueOnce(jsonResponse(underReviewDetail, 200))
      .mockResolvedValueOnce(jsonResponse([buildSummary({ status: 'UNDER_REVIEW' })], 200))
      // Make offer -> refresh
      .mockResolvedValueOnce(jsonResponse(offerMadeDetail, 201))
      .mockResolvedValueOnce(jsonResponse([buildSummary({ status: 'OFFER_ACCEPTED' })], 200))
      // Open OFFER_ACCEPTED -> Confirm shop acceptance -> refresh
      .mockResolvedValueOnce(jsonResponse(buildDetail({ status: 'OFFER_ACCEPTED' }), 200))
      .mockResolvedValueOnce(jsonResponse(shopAcceptedDetail, 200))
      .mockResolvedValueOnce(jsonResponse([buildSummary({ status: 'SHOP_ACCEPTED' })], 200))
      // Convert to draft inventory -> refresh
      .mockResolvedValueOnce(jsonResponse(conversionResult, 201))
      .mockResolvedValueOnce(jsonResponse([buildSummary({ status: 'COMPLETED' })], 200))

    renderApp(['/login'])
    await signIn(user)
    await screen.findByRole('heading', { name: /Shop Owner Dashboard/i })
    await user.click(screen.getByRole('link', { name: /^Relocation Reviews$/i }))

    expect(
      await screen.findByRole('heading', { name: /Relocation Sell-to-Shop Review Queue/i }),
    ).toBeInTheDocument()

    // Open SUBMITTED item — inventory conversion form must NOT be visible yet
    await user.click(screen.getByRole('button', { name: /^Review$/i }))
    expect(await screen.findByRole('button', { name: /Start review/i })).toBeInTheDocument()
    expect(
      screen.queryByRole('button', { name: /Convert to draft shop inventory/i }),
    ).not.toBeInTheDocument()

    // Start review -> offer validation rejects empty/zero amount, then sends valid offer
    await user.click(screen.getByRole('button', { name: /Start review/i }))
    await screen.findByRole('button', { name: /Send offer/i })
    await user.click(screen.getByRole('button', { name: /Send offer/i }))
    expect(await screen.findByText('Offer amount must be greater than zero.')).toBeInTheDocument()

    await user.type(screen.getByLabelText(/Offer amount/i), '41000')
    await user.click(screen.getByRole('button', { name: /Send offer/i }))
    expect(await screen.findByText(/Offer of LKR 41,000\.00 sent/i)).toBeInTheDocument()

    // Open OFFER_ACCEPTED submission -> Confirm shop acceptance -> Convert to draft inventory
    await user.click(screen.getByRole('button', { name: /^Review$/i }))
    await user.click(await screen.findByRole('button', { name: /Confirm shop acceptance/i }))

    expect(
      await screen.findByRole('button', { name: /Convert to draft shop inventory/i }),
    ).toBeInTheDocument()
    await user.type(screen.getByLabelText(/Rental rate \(LKR\)/i), '2500')
    await user.type(screen.getByLabelText(/Refundable deposit \(LKR\)/i), '5000')
    await user.click(screen.getByRole('button', { name: /Convert to draft shop inventory/i }))

    await waitFor(() => {
      expect(screen.getByText(/Created DRAFT shop inventory item/i)).toBeInTheDocument()
    })
  })

  it('blocks unauthorized roles from relocation seller and shop review routes and renders API error retry state', async () => {
    const user = userEvent.setup()
    fetchMock.mockResolvedValueOnce(jsonResponse(buildLoginResponse(['CUSTOMER']), 200))

    renderApp(['/login'], '/relocation/submissions')
    await signIn(user)
    await screen.findByRole('heading', { name: /Customer Dashboard/i })
    await user.click(screen.getByRole('button', { name: 'GoToTarget' }))
    expect(
      await screen.findByRole('heading', { name: /You do not have permission to view this page/i }),
    ).toBeInTheDocument()
    cleanup()

    // Shop review API failure renders friendly error + retry button
    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['SHOP_OWNER']), 200))
      .mockResolvedValueOnce(
        jsonResponse({ code: 'INTERNAL_ERROR', message: 'Queue unavailable' }, 500),
      )

    renderApp(['/login'], '/shops/relocation-reviews')
    await signIn(user)
    await screen.findByRole('heading', { name: /Shop Owner Dashboard/i })
    await user.click(screen.getByRole('button', { name: 'GoToTarget' }))
    expect(await screen.findByText(/Queue unavailable/i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Retry/i })).toBeInTheDocument()
  })
})
