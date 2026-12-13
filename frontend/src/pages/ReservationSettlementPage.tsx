import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { ConfirmDialog } from '../components/ConfirmDialog'
import { useAuth } from '../context/useAuth'
import { inspectionApi } from '../services/inspectionApi'
import { pricingApi } from '../services/pricingApi'
import { reservationApi } from '../services/reservationApi'
import { ApiError } from '../types/auth'
import { formatCurrency } from '../types/catalogue'
import type { ConditionInspection } from '../types/inspection'
import {
  SETTLEMENT_LINE_TYPE_LABELS,
  type RentalSettlement,
  type ReservationChargeBreakdown,
} from '../types/pricing'
import {
  RESERVATION_STATUS_LABELS,
  reservationStatusPillClass,
  type ReservationDetail,
} from '../types/reservation'

function toDateTimeLocalInput(iso: string): string {
  const date = new Date(iso)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getUTCFullYear()}-${pad(date.getUTCMonth() + 1)}-${pad(date.getUTCDate())}T${pad(date.getUTCHours())}:${pad(date.getUTCMinutes())}`
}

export function ReservationSettlementPage() {
  const { reservationId } = useParams<{ reservationId: string }>()
  const { accessToken, user, logout } = useAuth()
  const navigate = useNavigate()

  const isProviderOrAdmin =
    (user?.roles.includes('SHOP_OWNER') ?? false) ||
    (user?.roles.includes('INDIVIDUAL_LENDER') ?? false) ||
    (user?.roles.includes('ADMIN') ?? false)

  const [reservation, setReservation] = useState<ReservationDetail | null>(null)
  const [breakdown, setBreakdown] = useState<ReservationChargeBreakdown | null>(null)
  const [settlement, setSettlement] = useState<RentalSettlement | null>(null)
  const [inspections, setInspections] = useState<ConditionInspection[]>([])

  const [actualReturnInput, setActualReturnInput] = useState('')
  const [damageItemId, setDamageItemId] = useState('')
  const [damageInspectionId, setDamageInspectionId] = useState('')
  const [damageAmount, setDamageAmount] = useState('')
  const [damageReason, setDamageReason] = useState('')
  const [damageErrors, setDamageErrors] = useState<Record<string, string>>({})

  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [showFinalizeConfirm, setShowFinalizeConfirm] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [feedback, setFeedback] = useState<{
    kind: 'success' | 'error' | 'info'
    message: string
  } | null>(null)

  const handleApiError = useCallback(
    (err: unknown, fallback: string, isFatal = false) => {
      if (err instanceof ApiError) {
        if (err.status === 401) {
          logout('Your session has expired. Please sign in again.')
          navigate('/login', { replace: true })
          return
        }
        if (isFatal) {
          setError(err.message)
        } else {
          setFeedback({ kind: 'error', message: err.message })
        }
        return
      }
      if (isFatal) {
        setError(fallback)
      } else {
        setFeedback({ kind: 'error', message: fallback })
      }
    },
    [logout, navigate],
  )

  const loadData = useCallback(async () => {
    if (!accessToken || !reservationId) return
    setLoading(true)
    setError(null)
    try {
      const [resDetail, resBreakdown, resInspections] = await Promise.all([
        reservationApi.getReservationDetail(accessToken, reservationId),
        pricingApi.getChargeBreakdown(accessToken, reservationId),
        isProviderOrAdmin
          ? inspectionApi.listInspections(accessToken, reservationId).catch(() => [])
          : Promise.resolve([] as ConditionInspection[]),
      ])

      setReservation(resDetail)
      setBreakdown(resBreakdown)
      setInspections(resInspections)
      setDamageItemId(resDetail.items[0]?.rentalItemId ?? '')

      try {
        const existingSettlement = await pricingApi.getSettlement(accessToken, reservationId)
        setSettlement(existingSettlement)
        if (existingSettlement.actualReturnAt) {
          setActualReturnInput(toDateTimeLocalInput(existingSettlement.actualReturnAt))
        } else {
          setActualReturnInput(toDateTimeLocalInput(existingSettlement.agreedReturnAt))
        }
      } catch (settlementErr) {
        if (settlementErr instanceof ApiError && settlementErr.status === 404) {
          setSettlement(null)
          setActualReturnInput(`${resDetail.endDate}T00:00`)
        } else {
          throw settlementErr
        }
      }
    } catch (err) {
      handleApiError(err, 'Unable to load pricing and settlement details.', true)
    } finally {
      setLoading(false)
    }
  }, [accessToken, handleApiError, isProviderOrAdmin, reservationId])

  useEffect(() => {
    void loadData()
  }, [loadData])

  const handleCalculateSettlement = async (finalizeSettlement: boolean) => {
    if (!accessToken || !reservationId || busy) return
    setBusy(true)
    setFeedback(null)
    try {
      const isoReturn = actualReturnInput ? new Date(`${actualReturnInput}:00Z`).toISOString() : undefined
      const updated = await pricingApi.calculateSettlement(accessToken, reservationId, {
        actualReturnAt: isoReturn,
        finalizeSettlement,
      })
      setSettlement(updated)
      setShowFinalizeConfirm(false)
      setFeedback({
        kind: 'success',
        message: finalizeSettlement
          ? 'Final settlement has been locked and finalized.'
          : 'Settlement recalculated from backend pricing rules and recorded deductions.',
      })
    } catch (err) {
      setShowFinalizeConfirm(false)
      handleApiError(err, 'Unable to calculate settlement.')
    } finally {
      setBusy(false)
    }
  }

  const handleRecordDamage = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!accessToken || !reservationId || busy) return

    const errs: Record<string, string> = {}
    const parsedAmount = Number(damageAmount)
    if (damageAmount.trim() === '' || Number.isNaN(parsedAmount) || parsedAmount <= 0) {
      errs.amount = 'Deduction amount must be greater than zero.'
    }
    if (!damageReason.trim()) {
      errs.reason = 'A clear damage deduction reason is required.'
    }
    setDamageErrors(errs)
    if (Object.keys(errs).length > 0) return

    setBusy(true)
    setFeedback(null)
    try {
      const updated = await pricingApi.recordDamageDeduction(accessToken, reservationId, {
        rentalItemId: damageItemId || undefined,
        inspectionId: damageInspectionId || undefined,
        amount: parsedAmount,
        reason: damageReason.trim(),
      })
      setSettlement(updated)
      setDamageAmount('')
      setDamageReason('')
      setDamageErrors({})
      setFeedback({
        kind: 'success',
        message: 'Provider-reviewed damage deduction recorded and settlement totals updated.',
      })
    } catch (err) {
      handleApiError(err, 'Unable to record damage deduction.')
    } finally {
      setBusy(false)
    }
  }

  const backRoute = isProviderOrAdmin ? '/provider/reservations' : '/reservations'

  if (loading) {
    return (
      <section className="dashboard-card shop-management-card">
        <p className="field-hint" role="status">
          Loading pricing breakdown and settlement...
        </p>
      </section>
    )
  }

  if (error || !reservation || !breakdown) {
    return (
      <section className="dashboard-card shop-management-card">
        <div className="alert alert-error" role="alert">
          {error ?? 'Unable to load reservation settlement.'}
        </div>
        <div className="panel-actions">
          <Link to={backRoute} className="btn btn-secondary">
            Back to reservations
          </Link>
        </div>
      </section>
    )
  }

  const isFinalized = settlement?.status === 'FINALIZED'

  return (
    <section
      className="dashboard-card shop-management-card"
      aria-labelledby="settlement-heading"
    >
      <div className="detail-breadcrumb">
        <Link to={backRoute} className="btn btn-secondary btn-sm">
          &larr; Back to reservations
        </Link>
      </div>

      <div className="profile-header-row">
        <div>
          <p className="eyebrow">RENTAL PRICING &amp; FINAL SETTLEMENT</p>
          <div className="shop-detail-title-row">
            <h1 id="settlement-heading" className="dashboard-title">
              Settlement · {reservation.reservationReference}
            </h1>
            <span className={reservationStatusPillClass(reservation.status)}>
              {RESERVATION_STATUS_LABELS[reservation.status]}
            </span>
          </div>
          <p className="dashboard-summary">
            {reservation.providerDisplayName} &middot; Customer: {reservation.customerName} &middot;{' '}
            {reservation.startDate} &rarr; {reservation.endDate}
          </p>
        </div>

        <div className="shop-detail-actions">
          <Link
            to={`/reservations/${reservation.id}/inspections`}
            className="btn btn-secondary btn-sm"
          >
            Review condition inspections
          </Link>
          <Link
            to={`/reservations/${reservation.id}/payments`}
            className="btn btn-primary btn-sm"
          >
            Payments &amp; transactions
          </Link>
        </div>
      </div>

      {feedback && (
        <div
          className={`alert alert-${feedback.kind}`}
          role={feedback.kind === 'error' ? 'alert' : 'status'}
        >
          {feedback.message}
        </div>
      )}

      <div className="account-panel shop-form-panel">
        <h2 className="panel-title">Agreed reservation charge breakdown (snapshot)</h2>
        <dl className="account-details shop-details-grid">
          <div>
            <dt>Rental subtotal</dt>
            <dd>{formatCurrency(breakdown.rentalSubtotal)}</dd>
          </div>
          <div>
            <dt>Advance due at reservation</dt>
            <dd>{formatCurrency(breakdown.advanceAmountDue)}</dd>
          </div>
          <div>
            <dt>Remaining due at pickup</dt>
            <dd>{formatCurrency(breakdown.remainingPickupAmount)}</dd>
          </div>
          <div>
            <dt>Refundable security deposit</dt>
            <dd>{formatCurrency(breakdown.refundableDeposit)}</dd>
          </div>
          <div>
            <dt>Additional charges</dt>
            <dd>
              {breakdown.additionalChargesTotal > 0
                ? `${formatCurrency(breakdown.additionalChargesTotal)} (${breakdown.additionalChargeDescription})`
                : 'LKR 0.00'}
            </dd>
          </div>
          <div>
            <dt>Late fee policy snapshot</dt>
            <dd>
              {formatCurrency(breakdown.lateFeeRateSnapshot)} /{' '}
              {breakdown.lateFeeUnitSnapshot.toLowerCase()}
            </dd>
          </div>
          <div>
            <dt>Total estimated amount</dt>
            <dd>
              <strong>{formatCurrency(breakdown.totalEstimatedAmount)}</strong>
            </dd>
          </div>
        </dl>
      </div>

      {isProviderOrAdmin && !isFinalized && (
        <div className="inspections-comparison-grid">
          <div className="account-panel">
            <h2 className="panel-title">Calculate settlement &amp; late fees</h2>
            <p className="field-hint">
              Enter the actual return date/time (UTC) to compute overdue late fees from the saved
              pricing snapshot. Recalculating never duplicates auto-generated charges.
            </p>
            <div className="field-group">
              <label className="field-label" htmlFor="settlement-actual-return">
                Actual return date &amp; time (UTC)
              </label>
              <input
                id="settlement-actual-return"
                type="datetime-local"
                className="field-input"
                value={actualReturnInput}
                onChange={(e) => setActualReturnInput(e.target.value)}
                disabled={busy}
              />
            </div>
            <div className="panel-actions">
              <button
                type="button"
                className="btn btn-primary btn-sm"
                onClick={() => void handleCalculateSettlement(false)}
                disabled={busy}
              >
                {busy ? 'Calculating...' : 'Calculate settlement'}
              </button>
              {settlement && (
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => setShowFinalizeConfirm(true)}
                  disabled={busy}
                >
                  Finalize settlement
                </button>
              )}
            </div>
          </div>

          <div className="account-panel">
            <h2 className="panel-title">Record provider-reviewed damage deduction</h2>
            <p className="field-hint">
              Damage deductions are manually entered after reviewing pickup &amp; return inspection
              evidence.
            </p>
            <form className="auth-form" onSubmit={handleRecordDamage} noValidate>
              <div className="form-grid">
                <div className="field-group">
                  <label className="field-label" htmlFor="damage-item">
                    Rental item
                  </label>
                  <select
                    id="damage-item"
                    className="field-input"
                    value={damageItemId}
                    onChange={(e) => setDamageItemId(e.target.value)}
                    disabled={busy}
                  >
                    {reservation.items.map((item) => (
                      <option key={item.rentalItemId} value={item.rentalItemId}>
                        {item.itemName}
                      </option>
                    ))}
                  </select>
                </div>

                <div className="field-group">
                  <label className="field-label" htmlFor="damage-inspection">
                    Linked inspection <span className="field-optional">(optional)</span>
                  </label>
                  <select
                    id="damage-inspection"
                    className="field-input"
                    value={damageInspectionId}
                    onChange={(e) => setDamageInspectionId(e.target.value)}
                    disabled={busy}
                  >
                    <option value="">None linked</option>
                    {inspections.map((insp) => (
                      <option key={insp.id} value={insp.id}>
                        {insp.inspectionType} ({insp.status})
                      </option>
                    ))}
                  </select>
                </div>
              </div>

              <div className="field-group">
                <label className="field-label" htmlFor="damage-amount">
                  Deduction amount (LKR)
                </label>
                <input
                  id="damage-amount"
                  type="number"
                  min="0.01"
                  step="0.01"
                  className={`field-input${damageErrors.amount ? ' field-input-error' : ''}`}
                  value={damageAmount}
                  onChange={(e) => setDamageAmount(e.target.value)}
                  disabled={busy}
                />
                {damageErrors.amount && <p className="field-error">{damageErrors.amount}</p>}
              </div>

              <div className="field-group">
                <label className="field-label" htmlFor="damage-reason">
                  Damage reason / description
                </label>
                <textarea
                  id="damage-reason"
                  className={`field-input field-textarea${damageErrors.reason ? ' field-input-error' : ''}`}
                  rows={2}
                  value={damageReason}
                  onChange={(e) => setDamageReason(e.target.value)}
                  placeholder="Describe the verified damage observed in the return inspection..."
                  disabled={busy}
                />
                {damageErrors.reason && <p className="field-error">{damageErrors.reason}</p>}
              </div>

              <div className="panel-actions">
                <button type="submit" className="btn btn-secondary btn-sm" disabled={busy}>
                  {busy ? 'Recording...' : 'Add damage deduction'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      <div className="account-panel settlement-summary-panel">
        <div className="shop-detail-head">
          <h2 className="panel-title">Final settlement summary</h2>
          {settlement && (
            <span
              className={
                settlement.status === 'FINALIZED'
                  ? 'status-pill status-pill-approved'
                  : 'status-pill status-pill-pending'
              }
            >
              {settlement.status === 'FINALIZED' ? 'Finalized' : 'Draft'}
            </span>
          )}
        </div>

        {!settlement ? (
          <p className="field-hint">
            No final settlement has been calculated by the provider yet.
          </p>
        ) : (
          <>
            <dl className="account-details shop-details-grid">
              <div>
                <dt>Original rental amount</dt>
                <dd>{formatCurrency(settlement.originalRentalAmount)}</dd>
              </div>
              <div>
                <dt>Advance amount</dt>
                <dd>{formatCurrency(settlement.advanceAmount)}</dd>
              </div>
              <div>
                <dt>Remaining at pickup</dt>
                <dd>{formatCurrency(settlement.remainingPickupAmount)}</dd>
              </div>
              <div>
                <dt>Additional charges</dt>
                <dd>{formatCurrency(settlement.additionalChargesTotal)}</dd>
              </div>
              <div>
                <dt>Late return fees</dt>
                <dd>{formatCurrency(settlement.lateFeesTotal)}</dd>
              </div>
              <div>
                <dt>Damage deductions</dt>
                <dd>{formatCurrency(settlement.damageDeductionsTotal)}</dd>
              </div>
              <div>
                <dt>Total payable</dt>
                <dd>{formatCurrency(settlement.totalPayableAmount)}</dd>
              </div>
              <div>
                <dt>Amount already paid</dt>
                <dd>{formatCurrency(settlement.amountAlreadyPaid)}</dd>
              </div>
              <div>
                <dt>Refundable deposit held</dt>
                <dd>{formatCurrency(settlement.refundableDeposit)}</dd>
              </div>
              <div>
                <dt>Deducted from deposit</dt>
                <dd>{formatCurrency(settlement.depositDeductedAmount)}</dd>
              </div>
              <div>
                <dt>Final refundable amount</dt>
                <dd>
                  <strong className="condition-note-clean">
                    {formatCurrency(settlement.finalRefundableAmount)}
                  </strong>
                </dd>
              </div>
              <div>
                <dt>Final additional amount due</dt>
                <dd>
                  <strong className="condition-note-highlight">
                    {formatCurrency(settlement.finalAdditionalAmountDue)}
                  </strong>
                </dd>
              </div>
            </dl>

            {settlement.lineItems.length > 0 && (
              <div className="condition-summary-block">
                <h3 className="panel-title">Itemized charges &amp; deductions</h3>
                <div className="comparison-table-wrap">
                  <table className="comparison-table">
                    <thead>
                      <tr>
                        <th scope="col">Type</th>
                        <th scope="col">Reason / description</th>
                        <th scope="col">Recorded by</th>
                        <th scope="col">Amount</th>
                      </tr>
                    </thead>
                    <tbody>
                      {settlement.lineItems.map((line) => (
                        <tr key={line.id}>
                          <td>{SETTLEMENT_LINE_TYPE_LABELS[line.lineType]}</td>
                          <td>
                            {line.description}
                            {line.rentalItemName ? ` (${line.rentalItemName})` : ''}
                          </td>
                          <td>{line.recordedByName}</td>
                          <td>
                            <strong>{formatCurrency(line.amount)}</strong>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            )}
          </>
        )}
      </div>

      {showFinalizeConfirm && (
        <ConfirmDialog
          title="Finalize rental settlement?"
          message="Finalizing locks the late fees, damage deductions, and final refundable / additional due balances. This cannot be undone."
          confirmLabel="Finalize settlement"
          confirmingLabel="Finalizing..."
          confirmVariant="primary"
          confirming={busy}
          onConfirm={() => void handleCalculateSettlement(true)}
          onCancel={() => setShowFinalizeConfirm(false)}
        />
      )}
    </section>
  )
}
