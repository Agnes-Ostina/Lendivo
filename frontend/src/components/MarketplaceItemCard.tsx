import { Link } from 'react-router-dom'
import { formatCurrency, RENTAL_RATE_UNIT_SHORT } from '../types/catalogue'
import {
  buildShortConditionLabel,
  providerTypeLabel,
  type MarketplaceItemCard as MarketplaceItemCardData,
} from '../types/marketplace'

interface MarketplaceItemCardProps {
  item: MarketplaceItemCardData
  isCompared: boolean
  compareDisabled: boolean
  onToggleCompare: (item: MarketplaceItemCardData) => void
}

export function MarketplaceItemCard({
  item,
  isCompared,
  compareDisabled,
  onToggleCompare,
}: MarketplaceItemCardProps) {
  const conditionText = buildShortConditionLabel(item.conditionSummary)

  return (
    <article className="marketplace-card">
      <div className="marketplace-card-media">
        {item.primaryImageUrl ? (
          <img
            src={item.primaryImageUrl}
            alt={item.name}
            className="marketplace-card-img"
            loading="lazy"
          />
        ) : (
          <div className="marketplace-card-placeholder" aria-label="No item photo available">
            <span>No photo available</span>
          </div>
        )}
        <span
          className={`provider-type-badge ${
            item.provider.providerType === 'SHOP'
              ? 'provider-type-shop'
              : 'provider-type-lender'
          }`}
        >
          {providerTypeLabel(item.provider.providerType)}
        </span>
        {item.imageCount > 1 && (
          <span className="marketplace-photo-count">{item.imageCount} photos</span>
        )}
      </div>

      <div className="marketplace-card-body">
        <div className="marketplace-card-top">
          <span className="marketplace-category-tag">{item.categoryName}</span>
          <span className="marketplace-qty-tag">Qty {item.listedQuantity}</span>
        </div>

        <h2 className="marketplace-card-title">
          <Link to={`/marketplace/items/${item.id}`}>{item.name}</Link>
        </h2>

        <p className="marketplace-card-desc">{item.shortDescription}</p>

        <div className="marketplace-pricing-row">
          <div>
            <span className="marketplace-rate">
              {formatCurrency(item.rentalRate)}
              <span className="marketplace-rate-unit">
                {' '}
                / {RENTAL_RATE_UNIT_SHORT[item.rentalRateUnit]}
              </span>
            </span>
          </div>
          <span className="marketplace-deposit">
            Deposit: {formatCurrency(item.refundableDeposit)}
          </span>
        </div>

        <dl className="marketplace-meta-list">
          <div>
            <dt>Provider</dt>
            <dd>{item.provider.displayName}</dd>
          </div>
          <div>
            <dt>Location</dt>
            <dd>{item.itemLocation || item.provider.locationLabel || 'Sri Lanka'}</dd>
          </div>
          <div>
            <dt>Condition</dt>
            <dd
              className={
                item.conditionSummary.hasConditionNotes
                  ? 'condition-note-highlight'
                  : 'condition-note-clean'
              }
            >
              {conditionText}
            </dd>
          </div>
        </dl>

        <div className="marketplace-card-actions">
          <Link to={`/marketplace/items/${item.id}`} className="btn btn-primary btn-sm">
            View details
          </Link>
          <button
            type="button"
            className={`btn btn-sm ${isCompared ? 'btn-compare-active' : 'btn-secondary'}`}
            onClick={() => onToggleCompare(item)}
            disabled={!isCompared && compareDisabled}
            aria-pressed={isCompared}
          >
            {isCompared ? 'Comparing' : 'Compare'}
          </button>
        </div>
      </div>
    </article>
  )
}
