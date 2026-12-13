import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ConfirmDialog } from './ConfirmDialog'
import { formatCurrency, RENTAL_RATE_UNIT_SHORT } from '../types/catalogue'
import { providerTypeLabel } from '../types/marketplace'
import {
  NEXT_TRANSITION_ACTION_LABELS,
  RESERVATION_STATUS_LABELS,
  reservationStatusPillClass,
  type ReservationDetail,
  type ReservationStatus,
} from '../types/reservation'

interface ReservationDetailPanelProps {
  mode: 'customer' | 'provider'
  detail: ReservationDetail
  busy: boolean
  onCancelReservation: (reason?: string) => Promise<void>
  onTransitionStatus?: (targetStatus: ReservationStatus, note?: string) => Promise<void>
}

export function ReservationDetailPanel({
  mode,
  detail,
  busy,
  onCancelReservation,
  onTransitionStatus,
}: ReservationDetailPanelProps) {
  const [actionNote, setActionNote] = useState('')
  const [confirmKind, setConfirmKind] = useState<'cancel' | 'transition' | null>(null)

  const nextStatus = detail.nextOperationalStatus
  const nextActionLabel = nextStatus ? NEXT_TRANSITION_ACTION_LABELS[nextStatus] : undefined

  const handleConfirm = async () => {
    if (confirmKind === 'cancel') {
      await onCancelReservation(actionNote)
      setActionNote('')
      setConfirmKind(null)
    } else if (confirmKind === 'transition' && nextStatus && onTransitionStatus) {
      await onTransitionStatus(nextStatus, actionNote)
      setActionNote('')
      setConfirmKind(null)
    }
  }

  return (
    <div className="account-panel">
      <div className="shop-detail-head">
        <div>
          <div className="shop-detail-title-row">
            <h2 className="panel-title">{detail.reservationReference}</h2>
            <span className={reservationStatusPillClass(detail.status)}>
              {RESERVATION_STATUS_LABELS[detail.status]}
            </span>
          </div>
          <p className="field-hint">
            {detail.startDate} &rarr; {detail.endDate} ({detail.rentalDays} day
            {detail.rentalDays === 1 ? '' : 's'})
          </p>
        </div>

        <div className="shop-detail-actions">
          <Link
            to={`/reservations/${detail.id}/inspections`}
            className="btn btn-secondary btn-sm"
          >
            Condition inspections
          </Link>
          <Link
            to={`/reservations/${detail.id}/settlement`}
            className="btn btn-secondary btn-sm"
          >
            Pricing &amp; settlement
          </Link>
          <Link
            to={`/reservations/${detail.id}/payments`}
            className="btn btn-secondary btn-sm"
          >
            Payments
          </Link>
          {mode === 'provider' && nextStatus && nextActionLabel && onTransitionStatus && (
            <button
              type="button"
              className="btn btn-primary btn-sm"
              onClick={() => setConfirmKind('transition')}
              disabled={busy}
            >
              {nextActionLabel}
            </button>
          )}
          {detail.cancellable && (
            <button
              type="button"
              className="btn btn-danger-outline btn-sm"
              onClick={() => setConfirmKind('cancel')}
              disabled={busy}
            >
              Cancel reservation
            </button>
          )}
        </div>
      </div>

      <dl className="account-details shop-details-grid">
        <div>
          <dt>Provider</dt>
          <dd>
            {detail.providerDisplayName} ({providerTypeLabel(detail.providerType)})
          </dd>
        </div>
        <div>
          <dt>Customer</dt>
          <dd>
            {detail.customerName}
            {mode === 'provider' && detail.customerPhone ? ` · ${detail.customerPhone}` : ''}
          </dd>
        </div>
        <div>
          <dt>Rental subtotal</dt>
          <dd>{formatCurrency(detail.totalRentalAmount)}</dd>
        </div>
        <div>
          <dt>Refundable deposit</dt>
          <dd>{formatCurrency(detail.totalDepositAmount)}</dd>
        </div>
        <div>
          <dt>Grand total</dt>
          <dd>
            <strong>{formatCurrency(detail.grandTotalAmount)}</strong>
          </dd>
        </div>
        {detail.notes && (
          <div className="detail-span-full">
            <dt>Reservation notes</dt>
            <dd>{detail.notes}</dd>
          </div>
        )}
        {detail.cancellationReason && (
          <div className="detail-span-full">
            <dt>Cancellation reason</dt>
            <dd>{detail.cancellationReason}</dd>
          </div>
        )}
      </dl>

      <div className="condition-summary-block">
        <h3 className="panel-title">Reserved items</h3>
        <div className="comparison-table-wrap">
          <table className="comparison-table">
            <thead>
              <tr>
                <th scope="col">Item</th>
                <th scope="col">Qty</th>
                <th scope="col">Rate snapshot</th>
                <th scope="col">Rental total</th>
                <th scope="col">Deposit total</th>
              </tr>
            </thead>
            <tbody>
              {detail.items.map((line) => (
                <tr key={line.id}>
                  <td>{line.itemName}</td>
                  <td>{line.quantity}</td>
                  <td>
                    {formatCurrency(line.unitRentalRate)} /{' '}
                    {RENTAL_RATE_UNIT_SHORT[line.rentalRateUnit]}
                  </td>
                  <td>{formatCurrency(line.lineRentalTotal)}</td>
                  <td>{formatCurrency(line.lineDepositTotal)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {(detail.cancellable || (mode === 'provider' && nextStatus)) && (
        <div className="condition-summary-block">
          <div className="field-group">
            <label className="field-label" htmlFor="reservation-action-note">
              Action note / cancellation reason <span className="field-optional">(optional)</span>
            </label>
            <input
              id="reservation-action-note"
              type="text"
              className="field-input"
              value={actionNote}
              onChange={(e) => setActionNote(e.target.value)}
              placeholder="Add a brief note recorded in status history..."
              disabled={busy}
            />
          </div>
        </div>
      )}

      <div className="condition-summary-block">
        <h3 className="panel-title">Status history</h3>
        <ol className="status-timeline">
          {detail.statusHistory.map((entry) => (
            <li key={entry.id} className="status-timeline-item">
              <div className="status-timeline-head">
                <strong>
                  {entry.previousStatus
                    ? `${RESERVATION_STATUS_LABELS[entry.previousStatus]} → ${RESERVATION_STATUS_LABELS[entry.newStatus]}`
                    : RESERVATION_STATUS_LABELS[entry.newStatus]}
                </strong>
                <span className="field-hint">
                  {new Date(entry.changedAt).toLocaleString()} · {entry.changedByName}
                </span>
              </div>
              {entry.note && <p className="status-timeline-note">{entry.note}</p>}
            </li>
          ))}
        </ol>
      </div>

      {confirmKind === 'cancel' && (
        <ConfirmDialog
          title="Cancel reservation?"
          message={`Cancel reservation ${detail.reservationReference}? Reserved inventory will be released immediately.`}
          confirmLabel="Confirm cancellation"
          confirmingLabel="Cancelling..."
          confirmVariant="danger"
          confirming={busy}
          onConfirm={handleConfirm}
          onCancel={() => setConfirmKind(null)}
        />
      )}

      {confirmKind === 'transition' && nextStatus && nextActionLabel && (
        <ConfirmDialog
          title={`${nextActionLabel}?`}
          message={`Advance reservation ${detail.reservationReference} from ${RESERVATION_STATUS_LABELS[detail.status]} to ${RESERVATION_STATUS_LABELS[nextStatus]}?`}
          confirmLabel={nextActionLabel}
          confirmingLabel="Updating..."
          confirmVariant="primary"
          confirming={busy}
          onConfirm={handleConfirm}
          onCancel={() => setConfirmKind(null)}
        />
      )}
    </div>
  )
}
