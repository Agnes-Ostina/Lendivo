import { Link } from 'react-router-dom'
import { formatCurrency, RENTAL_RATE_UNIT_SHORT } from '../types/catalogue'
import {
  buildShortConditionLabel,
  providerTypeLabel,
  type MarketplaceItemCard,
} from '../types/marketplace'

interface ProviderComparisonPanelProps {
  items: MarketplaceItemCard[]
  onRemove: (itemId: string) => void
  onClearAll: () => void
}

export function ProviderComparisonPanel({
  items,
  onRemove,
  onClearAll,
}: ProviderComparisonPanelProps) {
  if (items.length === 0) {
    return null
  }

  return (
    <section
      className="account-panel comparison-panel"
      aria-label="Provider and listing comparison"
    >
      <div className="shop-detail-head">
        <div>
          <h2 className="panel-title">Compare listings ({items.length}/3)</h2>
          <p className="field-hint">
            Side-by-side comparison of rental rate, deposit, provider type, location, and condition
            notes.
          </p>
        </div>
        <button type="button" className="btn btn-secondary btn-sm" onClick={onClearAll}>
          Clear comparison
        </button>
      </div>

      <div className="comparison-table-wrap">
        <table className="comparison-table">
          <thead>
            <tr>
              <th scope="col">Attribute</th>
              {items.map((item) => (
                <th key={item.id} scope="col">
                  <div className="comparison-col-head">
                    <Link to={`/marketplace/items/${item.id}`}>{item.name}</Link>
                    <button
                      type="button"
                      className="btn-link-remove"
                      onClick={() => onRemove(item.id)}
                      aria-label={`Remove ${item.name} from comparison`}
                    >
                      Remove
                    </button>
                  </div>
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            <tr>
              <th scope="row">Rental rate</th>
              {items.map((item) => (
                <td key={item.id}>
                  <strong>
                    {formatCurrency(item.rentalRate)} / {RENTAL_RATE_UNIT_SHORT[item.rentalRateUnit]}
                  </strong>
                </td>
              ))}
            </tr>
            <tr>
              <th scope="row">Refundable deposit</th>
              {items.map((item) => (
                <td key={item.id}>{formatCurrency(item.refundableDeposit)}</td>
              ))}
            </tr>
            <tr>
              <th scope="row">Provider</th>
              {items.map((item) => (
                <td key={item.id}>
                  {item.provider.displayName} ({providerTypeLabel(item.provider.providerType)})
                </td>
              ))}
            </tr>
            <tr>
              <th scope="row">Location</th>
              {items.map((item) => (
                <td key={item.id}>{item.itemLocation || item.provider.locationLabel}</td>
              ))}
            </tr>
            <tr>
              <th scope="row">Listed quantity</th>
              {items.map((item) => (
                <td key={item.id}>{item.listedQuantity}</td>
              ))}
            </tr>
            <tr>
              <th scope="row">Condition notes</th>
              {items.map((item) => (
                <td key={item.id}>{buildShortConditionLabel(item.conditionSummary)}</td>
              ))}
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  )
}
