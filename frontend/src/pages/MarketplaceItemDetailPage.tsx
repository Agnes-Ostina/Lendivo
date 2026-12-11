import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { marketplaceApi } from '../services/marketplaceApi'
import { ApiError } from '../types/auth'
import { formatCurrency, RENTAL_RATE_UNIT_LABELS } from '../types/catalogue'
import { providerTypeLabel, type MarketplaceItemDetail } from '../types/marketplace'

export function MarketplaceItemDetailPage() {
  const { itemId } = useParams<{ itemId: string }>()

  const [item, setItem] = useState<MarketplaceItemDetail | null>(null)
  const [selectedImageIndex, setSelectedImageIndex] = useState(0)
  const [loading, setLoading] = useState(true)
  const [notFound, setNotFound] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [retryCounter, setRetryCounter] = useState(0)

  useEffect(() => {
    if (!itemId) {
      setNotFound(true)
      setLoading(false)
      return
    }
    const controller = new AbortController()
    setLoading(true)
    setNotFound(false)
    setError(null)
    setSelectedImageIndex(0)

    marketplaceApi
      .getItemDetail(itemId, controller.signal)
      .then((detail) => {
        setItem(detail)
      })
      .catch((err) => {
        if (err instanceof DOMException && err.name === 'AbortError') {
          return
        }
        if (err instanceof ApiError && err.status === 404) {
          setNotFound(true)
          return
        }
        setError(
          err instanceof ApiError
            ? err.message
            : 'Unable to load listing details. Please try again.',
        )
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setLoading(false)
        }
      })

    return () => controller.abort()
  }, [itemId, retryCounter])

  if (loading) {
    return (
      <section className="dashboard-card shop-management-card">
        <p className="field-hint" role="status">
          Loading rental item details...
        </p>
      </section>
    )
  }

  if (notFound) {
    return (
      <section className="dashboard-card shop-management-card">
        <p className="eyebrow">LISTING UNAVAILABLE</p>
        <h1 className="dashboard-title">Rental item not found</h1>
        <p className="dashboard-summary">
          This listing may have been unpublished or removed, or the link is no longer valid.
        </p>
        <div className="panel-actions">
          <Link to="/marketplace" className="btn btn-primary">
            Back to marketplace
          </Link>
        </div>
      </section>
    )
  }

  if (error || !item) {
    return (
      <section className="dashboard-card shop-management-card">
        <div className="alert alert-error marketplace-error-bar" role="alert">
          <span>{error ?? 'Unable to load listing details.'}</span>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => setRetryCounter((n) => n + 1)}
          >
            Retry
          </button>
        </div>
        <div className="panel-actions">
          <Link to="/marketplace" className="btn btn-secondary">
            Back to marketplace
          </Link>
        </div>
      </section>
    )
  }

  const activeImage = item.images[selectedImageIndex] ?? item.images[0] ?? null

  return (
    <section
      className="dashboard-card shop-management-card"
      aria-labelledby="item-detail-heading"
    >
      <div className="detail-breadcrumb">
        <Link to="/marketplace" className="btn btn-secondary btn-sm">
          &larr; Back to marketplace
        </Link>
      </div>

      <div className="item-detail-layout">
        <div className="item-gallery-col">
          <div className="item-main-image-wrap">
            {activeImage ? (
              <img
                src={activeImage.accessUrl}
                alt={activeImage.originalFilename || item.name}
                className="item-main-image"
              />
            ) : (
              <div className="marketplace-card-placeholder" aria-label="No item photo available">
                <span>No photo uploaded for this listing</span>
              </div>
            )}
          </div>

          {item.images.length > 1 && (
            <div className="item-thumb-strip" role="list" aria-label="Item image gallery">
              {item.images.map((img, idx) => (
                <button
                  key={img.id}
                  type="button"
                  className={`item-thumb-btn${idx === selectedImageIndex ? ' active' : ''}`}
                  onClick={() => setSelectedImageIndex(idx)}
                  aria-label={`View photo ${idx + 1}: ${img.originalFilename}`}
                >
                  <img src={img.accessUrl} alt={img.originalFilename} />
                </button>
              ))}
            </div>
          )}
        </div>

        <div className="item-info-col">
          <div className="shop-detail-title-row">
            <span className="marketplace-category-tag">{item.categoryName}</span>
            <span
              className={`provider-type-badge inline-badge ${
                item.provider.providerType === 'SHOP'
                  ? 'provider-type-shop'
                  : 'provider-type-lender'
              }`}
            >
              {providerTypeLabel(item.provider.providerType)}
            </span>
          </div>

          <h1 id="item-detail-heading" className="dashboard-title">
            {item.name}
          </h1>

          <div className="detail-pricing-card">
            <div className="detail-price-main">
              <span className="detail-price-amount">{formatCurrency(item.rentalRate)}</span>
              <span className="detail-price-unit">
                {RENTAL_RATE_UNIT_LABELS[item.rentalRateUnit]}
              </span>
            </div>
            <dl className="account-details">
              <div>
                <dt>Refundable deposit</dt>
                <dd>{formatCurrency(item.refundableDeposit)}</dd>
              </div>
              <div>
                <dt>Listed quantity</dt>
                <dd>{item.listedQuantity} unit{item.listedQuantity === 1 ? '' : 's'}</dd>
              </div>
              <div className="detail-span-full">
                <dt>Item location</dt>
                <dd>{item.itemLocation || item.provider.locationLabel}</dd>
              </div>
            </dl>
          </div>

          <div className="alert alert-info" role="note">
            <strong>Availability notice:</strong> {item.availabilityNote}
          </div>

          <div className="panel-actions">
            <button type="button" className="btn btn-primary" disabled>
              Online booking — Coming soon
            </button>
          </div>
        </div>
      </div>

      <div className="detail-sections-grid">
        <div className="account-panel">
          <h2 className="panel-title">Description</h2>
          <p className="detail-description-text">{item.description}</p>

          <div className="condition-summary-block">
            <h3 className="panel-title">Pre-rental item condition</h3>
            {item.condition.hasConditionNotes ? (
              <dl className="account-details">
                {item.condition.preExistingDamage && (
                  <div>
                    <dt>Pre-existing damage</dt>
                    <dd>{item.condition.preExistingDamage}</dd>
                  </div>
                )}
                {item.condition.wearAndTear && (
                  <div>
                    <dt>Wear and tear</dt>
                    <dd>{item.condition.wearAndTear}</dd>
                  </div>
                )}
                {item.condition.missingAccessories && (
                  <div>
                    <dt>Missing accessories</dt>
                    <dd>{item.condition.missingAccessories}</dd>
                  </div>
                )}
                {item.condition.specialNotes && (
                  <div className="detail-span-full">
                    <dt>Special notes</dt>
                    <dd>{item.condition.specialNotes}</dd>
                  </div>
                )}
              </dl>
            ) : (
              <p className="field-hint">
                No pre-existing damage, wear, or missing accessories reported by the provider.
              </p>
            )}
          </div>
        </div>

        <div className="account-panel">
          <div className="shop-detail-title-row">
            <h2 className="panel-title">Provider details</h2>
            {item.provider.verified && (
              <span className="status-pill status-pill-approved">Approved provider</span>
            )}
          </div>

          <dl className="account-details shop-details-grid">
            <div>
              <dt>Provider name</dt>
              <dd>{item.provider.displayName}</dd>
            </div>
            <div>
              <dt>Provider type</dt>
              <dd>{providerTypeLabel(item.provider.providerType)}</dd>
            </div>
            <div>
              <dt>Location</dt>
              <dd>{item.provider.locationLabel}</dd>
            </div>
            {item.provider.branchName && (
              <div>
                <dt>Shop branch</dt>
                <dd>{item.provider.branchName}</dd>
              </div>
            )}
            {item.provider.operatingHours && (
              <div className="detail-span-full">
                <dt>Operating hours</dt>
                <dd>{item.provider.operatingHours}</dd>
              </div>
            )}
            {item.provider.description && (
              <div className="detail-span-full">
                <dt>About this provider</dt>
                <dd>{item.provider.description}</dd>
              </div>
            )}
            {item.provider.rentalTerms && (
              <div className="detail-span-full">
                <dt>Shop rental terms</dt>
                <dd>{item.provider.rentalTerms}</dd>
              </div>
            )}
          </dl>
        </div>
      </div>
    </section>
  )
}
