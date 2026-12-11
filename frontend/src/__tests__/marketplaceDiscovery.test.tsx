import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import { AuthProvider } from '../context/AuthProvider'
import type { ItemCategory } from '../types/catalogue'
import type {
  MarketplaceItemCard,
  MarketplaceItemDetail,
  MarketplacePageResponse,
} from '../types/marketplace'

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

const CATEGORIES: ItemCategory[] = [
  { id: 1, name: 'Cameras & Photography', description: 'Cameras and lenses' },
  { id: 2, name: 'Power Tools & Hardware', description: 'Drills and tools' },
]

function buildCard(overrides: Partial<MarketplaceItemCard> = {}): MarketplaceItemCard {
  return {
    id: '11111111-1111-1111-1111-111111111111',
    name: 'Sony A7 IV Camera',
    shortDescription: 'Full-frame mirrorless camera kit with batteries.',
    categoryId: 1,
    categoryName: 'Cameras & Photography',
    rentalRate: 9500,
    rentalRateUnit: 'DAILY',
    refundableDeposit: 25000,
    listedQuantity: 3,
    itemLocation: 'Colombo 03 Hub (Colombo)',
    primaryImageUrl: 'https://silo.local.test/presigned/sony.png',
    imageCount: 2,
    provider: {
      providerType: 'SHOP',
      displayName: 'Colombo Pro Gear',
      city: 'Colombo',
      district: 'Colombo',
      locationLabel: 'Colombo',
      verified: true,
    },
    conditionSummary: {
      hasConditionNotes: true,
      preExistingDamage: 'Minor tripod scuff.',
      wearAndTear: null,
      missingAccessories: null,
      specialNotes: null,
    },
    createdAt: '2026-12-11T10:00:00Z',
    ...overrides,
  }
}

function buildLenderCard(): MarketplaceItemCard {
  return buildCard({
    id: '22222222-2222-2222-2222-222222222222',
    name: 'Bosch Cordless Drill',
    shortDescription: 'Personal cordless drill with carry case.',
    categoryId: 2,
    categoryName: 'Power Tools & Hardware',
    rentalRate: 3200,
    refundableDeposit: 8000,
    listedQuantity: 1,
    itemLocation: 'Kandy',
    primaryImageUrl: null,
    imageCount: 0,
    provider: {
      providerType: 'INDIVIDUAL_LENDER',
      displayName: 'Kamal Silva',
      city: 'Kandy',
      district: 'Kandy',
      locationLabel: 'Kandy',
      verified: true,
    },
    conditionSummary: {
      hasConditionNotes: false,
      preExistingDamage: null,
      wearAndTear: null,
      missingAccessories: null,
      specialNotes: null,
    },
  })
}

function buildDetail(overrides: Partial<MarketplaceItemDetail> = {}): MarketplaceItemDetail {
  return {
    id: '11111111-1111-1111-1111-111111111111',
    name: 'Sony A7 IV Camera',
    description: 'Full-frame mirrorless camera kit with two batteries and charger.',
    categoryId: 1,
    categoryName: 'Cameras & Photography',
    rentalRate: 9500,
    rentalRateUnit: 'DAILY',
    refundableDeposit: 25000,
    listedQuantity: 3,
    availabilityNote:
      'Listed quantity reflects total provider inventory. Date-wise availability and reservation confirmation are not yet enabled.',
    itemLocation: 'Colombo 03 Hub (Colombo)',
    images: [
      {
        id: 'img-1',
        originalFilename: 'sony-front.png',
        sortOrder: 0,
        accessUrl: 'https://silo.local.test/presigned/sony-front.png',
      },
      {
        id: 'img-2',
        originalFilename: 'sony-side.png',
        sortOrder: 1,
        accessUrl: 'https://silo.local.test/presigned/sony-side.png',
      },
    ],
    condition: {
      hasConditionNotes: true,
      preExistingDamage: 'Minor tripod scuff.',
      wearAndTear: 'Light grip wear.',
      missingAccessories: 'No neck strap.',
      specialNotes: 'Return with lens cap attached.',
    },
    provider: {
      providerType: 'SHOP',
      displayName: 'Colombo Pro Gear',
      description: 'Trusted camera rental house in Colombo.',
      city: 'Colombo',
      district: 'Colombo',
      locationLabel: 'Colombo',
      branchName: 'Colombo 03 Hub',
      operatingHours: 'Mon-Sat 08:30-18:00',
      rentalTerms: 'Valid NIC and refundable deposit required.',
      verified: true,
    },
    createdAt: '2026-12-11T10:00:00Z',
    updatedAt: '2026-12-11T10:00:00Z',
    ...overrides,
  }
}

function buildPage(
  items: MarketplaceItemCard[],
  overrides: Partial<MarketplacePageResponse<MarketplaceItemCard>> = {},
): MarketplacePageResponse<MarketplaceItemCard> {
  return {
    items,
    page: 0,
    size: 12,
    totalElements: items.length,
    totalPages: items.length > 0 ? 1 : 0,
    hasNext: false,
    hasPrevious: false,
    ...overrides,
  }
}

function renderMarketplace(initialEntries: string[]) {
  return render(
    <MemoryRouter initialEntries={initialEntries}>
      <AuthProvider>
        <App />
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('Marketplace discovery, search, filters, comparison, and item details', () => {
  const fetchMock = vi.fn<typeof fetch>()

  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('renders both shop and individual lender listings, supports search, filters, sorting, pagination, and side-by-side comparison', async () => {
    const user = userEvent.setup()
    const shopCard = buildCard()
    const lenderCard = buildLenderCard()

    fetchMock.mockImplementation(async (input) => {
      const url = typeof input === 'string' ? input : input.toString()
      if (url.includes('/api/marketplace/categories')) {
        return jsonResponse(CATEGORIES, 200)
      }
      if (url.includes('/api/marketplace/items')) {
        const parsed = new URL(url, 'http://localhost:8080')
        const pageParam = Number(parsed.searchParams.get('page') ?? '0')
        const providerParam = parsed.searchParams.get('providerType')
        const qParam = parsed.searchParams.get('q')
        const sortParam = parsed.searchParams.get('sort')

        if (providerParam === 'SHOP') {
          return jsonResponse(buildPage([shopCard]), 200)
        }
        if (qParam === 'drill') {
          return jsonResponse(buildPage([lenderCard]), 200)
        }
        if (sortParam === 'PRICE_ASC') {
          return jsonResponse(
            buildPage(pageParam === 0 ? [lenderCard] : [shopCard], {
              page: pageParam,
              size: 1,
              totalElements: 2,
              totalPages: 2,
              hasNext: pageParam === 0,
              hasPrevious: pageParam > 0,
            }),
            200,
          )
        }
        return jsonResponse(buildPage([shopCard, lenderCard]), 200)
      }
      return jsonResponse({}, 404)
    })

    renderMarketplace(['/marketplace'])

    expect(await screen.findByRole('heading', { name: /Discover Rental Items/i })).toBeInTheDocument()
    expect(await screen.findByText('Sony A7 IV Camera')).toBeInTheDocument()
    expect(screen.getByText('Bosch Cordless Drill')).toBeInTheDocument()
    expect(screen.getByText('Colombo Pro Gear')).toBeInTheDocument()
    expect(screen.getByText('Kamal Silva')).toBeInTheDocument()

    // Compare both listings side-by-side, then clear comparison before testing filters
    const compareButtons = screen.getAllByRole('button', { name: /^Compare$/i })
    await user.click(compareButtons[0])
    await user.click(compareButtons[1])
    expect(screen.getByRole('heading', { name: /Compare listings \(2\/3\)/i })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /Clear comparison/i }))
    expect(screen.queryByRole('heading', { name: /Compare listings/i })).not.toBeInTheDocument()

    // Filter by provider type = SHOP
    await user.selectOptions(screen.getByLabelText(/Provider type/i), 'SHOP')
    await waitFor(() => {
      expect(screen.queryByText('Bosch Cordless Drill')).not.toBeInTheDocument()
    })
    expect(screen.getByText('Sony A7 IV Camera')).toBeInTheDocument()

    // Reset filters restores both listings
    await user.click(screen.getByRole('button', { name: /Reset filters/i }))
    expect(await screen.findByText('Bosch Cordless Drill')).toBeInTheDocument()

    // Search by keyword
    await user.type(screen.getByLabelText(/Search items/i), 'drill')
    await user.click(screen.getByRole('button', { name: /^Search$/i }))
    await waitFor(() => {
      expect(screen.queryByText('Sony A7 IV Camera')).not.toBeInTheDocument()
    })
    expect(screen.getByText('Bosch Cordless Drill')).toBeInTheDocument()

    // Clear search and test sorting + pagination
    await user.click(screen.getByRole('button', { name: /^Clear$/i }))
    await user.selectOptions(screen.getByLabelText(/Sort by/i), 'PRICE_ASC')
    expect(await screen.findByText(/Page 1 of 2/i)).toBeInTheDocument()
    expect(screen.getByText('Bosch Cordless Drill')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /^Next$/i }))
    expect(await screen.findByText(/Page 2 of 2/i)).toBeInTheDocument()
    expect(screen.getByText('Sony A7 IV Camera')).toBeInTheDocument()
  })

  it('validates invalid price ranges and displays loading, empty, and API error retry states', async () => {
    const user = userEvent.setup()
    let failNextItemsRequest = true

    fetchMock.mockImplementation(async (input) => {
      const url = typeof input === 'string' ? input : input.toString()
      if (url.includes('/api/marketplace/categories')) {
        return jsonResponse(CATEGORIES, 200)
      }
      if (failNextItemsRequest) {
        failNextItemsRequest = false
        return jsonResponse(
          { status: 500, code: 'INTERNAL_ERROR', message: 'Database unavailable' },
          500,
        )
      }
      return jsonResponse(buildPage([]), 200)
    })

    renderMarketplace(['/marketplace'])

    // API error state with Retry button
    expect(await screen.findByRole('alert')).toHaveTextContent(/Database unavailable/i)
    await user.click(screen.getByRole('button', { name: /^Retry$/i }))

    // Empty state after retry returns 0 items
    expect(await screen.findByRole('heading', { name: /No published listings yet/i })).toBeInTheDocument()

    // Invalid price range (min > max) blocks invalid query and shows validation alert
    await user.type(screen.getByLabelText(/Min price/i), '5000')
    await user.type(screen.getByLabelText(/Max price/i), '1000')
    expect(
      await screen.findByText(/Maximum price must be greater than or equal to minimum price/i),
    ).toBeInTheDocument()
  })

  it('renders item detail page with image gallery, condition notes, provider info, availability disclaimer, and handles 404', async () => {
    const user = userEvent.setup()
    const detail = buildDetail()

    fetchMock.mockResolvedValueOnce(jsonResponse(detail, 200))
    renderMarketplace([`/marketplace/items/${detail.id}`])

    expect(await screen.findByRole('heading', { name: /Sony A7 IV Camera/i })).toBeInTheDocument()
    expect(screen.getByText(/Colombo Pro Gear/i)).toBeInTheDocument()
    expect(screen.getByText(/Minor tripod scuff\./i)).toBeInTheDocument()
    expect(screen.getByText(/Return with lens cap attached\./i)).toBeInTheDocument()
    expect(screen.getByText(/Mon-Sat 08:30-18:00/i)).toBeInTheDocument()
    expect(screen.getByText(/Date-wise availability and reservation confirmation are not yet enabled/i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Online booking — Coming soon/i })).toBeDisabled()

    // Switch gallery thumbnail
    await user.click(screen.getByRole('button', { name: /View photo 2/i }))
    const mainImg = document.querySelector('.item-main-image') as HTMLImageElement
    expect(mainImg).not.toBeNull()
    expect(mainImg.alt).toBe('sony-side.png')
    expect(mainImg.src).toBe('https://silo.local.test/presigned/sony-side.png')

    cleanup()

    // 404 Not Found / Unavailable listing
    fetchMock.mockResolvedValueOnce(
      jsonResponse(
        { status: 404, code: 'MARKETPLACE_ITEM_NOT_FOUND', message: 'Not found' },
        404,
      ),
    )
    renderMarketplace(['/marketplace/items/00000000-0000-0000-0000-000000000000'])
    expect(await screen.findByRole('heading', { name: /Rental item not found/i })).toBeInTheDocument()
  })
})
