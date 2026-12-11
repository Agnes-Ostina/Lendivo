import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { MarketplaceItemCard } from '../components/MarketplaceItemCard'
import { ProviderComparisonPanel } from '../components/ProviderComparisonPanel'
import { marketplaceApi } from '../services/marketplaceApi'
import { ApiError } from '../types/auth'
import type { ItemCategory } from '../types/catalogue'
import {
  MARKETPLACE_SORT_LABELS,
  PROVIDER_FILTER_LABELS,
  type MarketplaceItemCard as MarketplaceItemCardData,
  type MarketplacePageResponse,
  type MarketplaceProviderFilter,
  type MarketplaceSortOption,
} from '../types/marketplace'

const PAGE_SIZE = 12
const MAX_COMPARE_ITEMS = 3
const SORT_OPTIONS: MarketplaceSortOption[] = ['NEWEST', 'PRICE_ASC', 'PRICE_DESC']
const PROVIDER_FILTERS: MarketplaceProviderFilter[] = ['ALL', 'SHOP', 'INDIVIDUAL_LENDER']

export function MarketplacePage() {
  const [categories, setCategories] = useState<ItemCategory[]>([])

  // Controlled filter inputs
  const [searchInput, setSearchInput] = useState('')
  const [debouncedQuery, setDebouncedQuery] = useState('')
  const [categoryId, setCategoryId] = useState('')
  const [providerType, setProviderType] = useState<MarketplaceProviderFilter>('ALL')
  const [locationInput, setLocationInput] = useState('')
  const [debouncedLocation, setDebouncedLocation] = useState('')
  const [minPriceInput, setMinPriceInput] = useState('')
  const [maxPriceInput, setMaxPriceInput] = useState('')
  const [sort, setSort] = useState<MarketplaceSortOption>('NEWEST')
  const [page, setPage] = useState(0)

  const [priceError, setPriceError] = useState<string | null>(null)
  const [appliedMinPrice, setAppliedMinPrice] = useState<number | undefined>(undefined)
  const [appliedMaxPrice, setAppliedMaxPrice] = useState<number | undefined>(undefined)

  const [result, setResult] = useState<MarketplacePageResponse<MarketplaceItemCardData> | null>(
    null,
  )
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [retryCounter, setRetryCounter] = useState(0)

  const [comparedItems, setComparedItems] = useState<MarketplaceItemCardData[]>([])

  // Load public categories once
  useEffect(() => {
    const controller = new AbortController()
    marketplaceApi
      .listCategories(controller.signal)
      .then(setCategories)
      .catch(() => {
        // Non-fatal: category dropdown falls back to "All categories"
      })
    return () => controller.abort()
  }, [])

  // Debounce keyword & location typing
  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedQuery(searchInput.trim())
      setPage(0)
    }, 250)
    return () => window.clearTimeout(timer)
  }, [searchInput])

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedLocation(locationInput.trim())
      setPage(0)
    }, 250)
    return () => window.clearTimeout(timer)
  }, [locationInput])

  // Validate and apply price inputs
  useEffect(() => {
    const minStr = minPriceInput.trim()
    const maxStr = maxPriceInput.trim()

    const parsedMin = minStr === '' ? undefined : Number(minStr)
    const parsedMax = maxStr === '' ? undefined : Number(maxStr)

    if (parsedMin !== undefined && (Number.isNaN(parsedMin) || parsedMin < 0)) {
      setPriceError('Minimum price cannot be negative.')
      return
    }
    if (parsedMax !== undefined && (Number.isNaN(parsedMax) || parsedMax < 0)) {
      setPriceError('Maximum price cannot be negative.')
      return
    }
    if (parsedMin !== undefined && parsedMax !== undefined && parsedMin > parsedMax) {
      setPriceError('Maximum price must be greater than or equal to minimum price.')
      return
    }

    setPriceError(null)
    setAppliedMinPrice(parsedMin)
    setAppliedMaxPrice(parsedMax)
    setPage(0)
  }, [minPriceInput, maxPriceInput])

  const fetchListings = useCallback(
    async (signal: AbortSignal) => {
      setLoading(true)
      setError(null)
      try {
        const data = await marketplaceApi.searchItems(
          {
            q: debouncedQuery || undefined,
            categoryId: categoryId ? Number(categoryId) : undefined,
            providerType,
            location: debouncedLocation || undefined,
            minPrice: appliedMinPrice,
            maxPrice: appliedMaxPrice,
            sort,
            page,
            size: PAGE_SIZE,
          },
          signal,
        )
        setResult(data)
      } catch (err) {
        if (err instanceof DOMException && err.name === 'AbortError') {
          return
        }
        setError(
          err instanceof ApiError
            ? err.message
            : 'Unable to load marketplace listings. Please try again.',
        )
      } finally {
        if (!signal.aborted) {
          setLoading(false)
        }
      }
    },
    [
      appliedMaxPrice,
      appliedMinPrice,
      categoryId,
      debouncedLocation,
      debouncedQuery,
      page,
      providerType,
      sort,
    ],
  )

  useEffect(() => {
    if (priceError) {
      return
    }
    const controller = new AbortController()
    void fetchListings(controller.signal)
    return () => controller.abort()
  }, [fetchListings, priceError, retryCounter])

  const hasActiveFilters = Boolean(
    searchInput.trim() ||
      categoryId ||
      providerType !== 'ALL' ||
      locationInput.trim() ||
      minPriceInput.trim() ||
      maxPriceInput.trim() ||
      sort !== 'NEWEST',
  )

  const handleSearchSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    setDebouncedQuery(searchInput.trim())
    setDebouncedLocation(locationInput.trim())
    setPage(0)
  }

  const handleResetFilters = () => {
    setSearchInput('')
    setDebouncedQuery('')
    setCategoryId('')
    setProviderType('ALL')
    setLocationInput('')
    setDebouncedLocation('')
    setMinPriceInput('')
    setMaxPriceInput('')
    setAppliedMinPrice(undefined)
    setAppliedMaxPrice(undefined)
    setPriceError(null)
    setSort('NEWEST')
    setPage(0)
  }

  const handleToggleCompare = (item: MarketplaceItemCardData) => {
    setComparedItems((prev) => {
      if (prev.some((existing) => existing.id === item.id)) {
        return prev.filter((existing) => existing.id !== item.id)
      }
      if (prev.length >= MAX_COMPARE_ITEMS) {
        return prev
      }
      return [...prev, item]
    })
  }

  const totalElements = result?.totalElements ?? 0
  const totalPages = result?.totalPages ?? 0
  const startIdx = totalElements === 0 ? 0 : page * PAGE_SIZE + 1
  const endIdx = Math.min(totalElements, (page + 1) * PAGE_SIZE)

  return (
    <section className="marketplace-shell" aria-labelledby="marketplace-heading">
      <div className="marketplace-header">
        <div>
          <p className="eyebrow">MULTI-VENDOR RENTAL MARKETPLACE</p>
          <h1 id="marketplace-heading" className="dashboard-title">
            Discover Rental Items
          </h1>
          <p className="dashboard-summary">
            Search and compare published rental listings from verified rental shops and individual
            lenders across Sri Lanka.
          </p>
        </div>
      </div>

      <form
        className="marketplace-controls account-panel"
        onSubmit={handleSearchSubmit}
        role="search"
        aria-label="Search and filter rental listings"
      >
        <div className="marketplace-search-row">
          <div className="field-group marketplace-search-field">
            <label className="field-label" htmlFor="marketplace-search">
              Search items
            </label>
            <div className="search-input-wrap">
              <input
                id="marketplace-search"
                type="search"
                className="field-input"
                value={searchInput}
                onChange={(e) => setSearchInput(e.target.value)}
                placeholder="Search by item name or keyword (e.g. camera, tent, drill)..."
              />
              {searchInput && (
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => {
                    setSearchInput('')
                    setDebouncedQuery('')
                    setPage(0)
                  }}
                >
                  Clear
                </button>
              )}
              <button type="submit" className="btn btn-primary btn-sm">
                Search
              </button>
            </div>
          </div>
        </div>

        <div className="marketplace-filters-grid">
          <div className="field-group">
            <label className="field-label" htmlFor="filter-category">
              Category
            </label>
            <select
              id="filter-category"
              className="field-input"
              value={categoryId}
              onChange={(e) => {
                setCategoryId(e.target.value)
                setPage(0)
              }}
            >
              <option value="">All categories</option>
              {categories.map((cat) => (
                <option key={cat.id} value={String(cat.id)}>
                  {cat.name}
                </option>
              ))}
            </select>
          </div>

          <div className="field-group">
            <label className="field-label" htmlFor="filter-provider-type">
              Provider type
            </label>
            <select
              id="filter-provider-type"
              className="field-input"
              value={providerType}
              onChange={(e) => {
                setProviderType(e.target.value as MarketplaceProviderFilter)
                setPage(0)
              }}
            >
              {PROVIDER_FILTERS.map((opt) => (
                <option key={opt} value={opt}>
                  {PROVIDER_FILTER_LABELS[opt]}
                </option>
              ))}
            </select>
          </div>

          <div className="field-group">
            <label className="field-label" htmlFor="filter-location">
              Location (city or district)
            </label>
            <input
              id="filter-location"
              type="text"
              className="field-input"
              value={locationInput}
              onChange={(e) => setLocationInput(e.target.value)}
              placeholder="e.g. Colombo, Kandy"
            />
          </div>

          <div className="field-group">
            <label className="field-label" htmlFor="filter-min-price">
              Min price (LKR)
            </label>
            <input
              id="filter-min-price"
              type="number"
              min="0"
              step="100"
              className={`field-input${priceError ? ' field-input-error' : ''}`}
              value={minPriceInput}
              onChange={(e) => setMinPriceInput(e.target.value)}
              placeholder="0"
            />
          </div>

          <div className="field-group">
            <label className="field-label" htmlFor="filter-max-price">
              Max price (LKR)
            </label>
            <input
              id="filter-max-price"
              type="number"
              min="0"
              step="100"
              className={`field-input${priceError ? ' field-input-error' : ''}`}
              value={maxPriceInput}
              onChange={(e) => setMaxPriceInput(e.target.value)}
              placeholder="Any"
            />
          </div>

          <div className="field-group">
            <label className="field-label" htmlFor="filter-sort">
              Sort by
            </label>
            <select
              id="filter-sort"
              className="field-input"
              value={sort}
              onChange={(e) => {
                setSort(e.target.value as MarketplaceSortOption)
                setPage(0)
              }}
            >
              {SORT_OPTIONS.map((opt) => (
                <option key={opt} value={opt}>
                  {MARKETPLACE_SORT_LABELS[opt]}
                </option>
              ))}
            </select>
          </div>
        </div>

        {priceError && (
          <div className="alert alert-error" role="alert">
            {priceError}
          </div>
        )}

        <div className="marketplace-controls-footer">
          <p className="field-hint">
            {loading && !result
              ? 'Searching marketplace...'
              : totalElements === 0
                ? '0 matching listings'
                : `Showing ${startIdx}–${endIdx} of ${totalElements} listing${totalElements === 1 ? '' : 's'}`}
          </p>
          {hasActiveFilters && (
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={handleResetFilters}
            >
              Reset filters
            </button>
          )}
        </div>
      </form>

      <ProviderComparisonPanel
        items={comparedItems}
        onRemove={(id) => setComparedItems((prev) => prev.filter((item) => item.id !== id))}
        onClearAll={() => setComparedItems([])}
      />

      {error && (
        <div className="alert alert-error marketplace-error-bar" role="alert">
          <span>{error}</span>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => setRetryCounter((n) => n + 1)}
          >
            Retry
          </button>
        </div>
      )}

      {loading ? (
        <div className="empty-state-panel" role="status" aria-live="polite">
          <p>Loading marketplace rental listings...</p>
        </div>
      ) : !error && result && result.items.length === 0 ? (
        <div className="empty-state-panel">
          <h2>{hasActiveFilters ? 'No listings match your filters' : 'No published listings yet'}</h2>
          <p>
            {hasActiveFilters
              ? 'Try broadening your search keywords, location, or price range.'
              : 'Approved rental shops and individual lenders have not published items yet.'}
          </p>
          {hasActiveFilters && (
            <div className="empty-state-actions">
              <button type="button" className="btn btn-secondary" onClick={handleResetFilters}>
                Reset all filters
              </button>
            </div>
          )}
        </div>
      ) : (
        result &&
        result.items.length > 0 && (
          <>
            <div className="marketplace-grid">
              {result.items.map((item) => {
                const isCompared = comparedItems.some((c) => c.id === item.id)
                return (
                  <MarketplaceItemCard
                    key={item.id}
                    item={item}
                    isCompared={isCompared}
                    compareDisabled={comparedItems.length >= MAX_COMPARE_ITEMS}
                    onToggleCompare={handleToggleCompare}
                  />
                )
              })}
            </div>

            {totalPages > 1 && (
              <nav className="pagination-bar" aria-label="Marketplace pagination">
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={!result.hasPrevious}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                >
                  Previous
                </button>
                <span className="pagination-status">
                  Page {result.page + 1} of {totalPages}
                </span>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={!result.hasNext}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                </button>
              </nav>
            )}
          </>
        )
      )}
    </section>
  )
}
