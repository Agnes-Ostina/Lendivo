import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { useAuth } from '../context/useAuth'
import {
  confirmPhysicalPayment,
  getReservationPayments,
  initiatePayment,
} from '../services/paymentApi'
import { reservationApi } from '../services/reservationApi'
import { ApiError } from '../types/auth'
import { formatCurrency } from '../types/catalogue'
import {
  PAYMENT_METHOD_LABELS,
  PAYMENT_PURPOSE_LABELS,
  PAYMENT_STATUS_LABELS,
  paymentStatusPillClass,
  type PayHereCheckoutData,
  type PaymentMethod,
  type PaymentPurpose,
  type PaymentTransaction,
  type ReservationPaymentSummary,
} from '../types/payment'
import {
  RESERVATION_STATUS_LABELS,
  reservationStatusPillClass,
  type ReservationDetail,
} from '../types/reservation'

function pickDefaultPurpose(summary: ReservationPaymentSummary): PaymentPurpose {
  if (summary.advanceAmountDue > 0 && !summary.advancePaid && summary.reservationStatus === 'RESERVED') {
    return 'ADVANCE_PAYMENT'
  }
  if (
    summary.remainingPickupAmount > 0 &&
    !summary.remainingPickupPaid &&
    (summary.reservationStatus === 'ADVANCE_PAID' ||
      (summary.reservationStatus === 'RESERVED' && summary.advanceAmountDue === 0))
  ) {
    return 'REMAINING_PICKUP'
  }
  if (
    summary.finalAdditionalAmountDue > 0 &&
    !summary.finalSettlementPaid &&
    (summary.reservationStatus === 'RETURNED' ||
      summary.reservationStatus === 'QUALITY_TEST' ||
      summary.reservationStatus === 'FINAL_SETTLEMENT')
  ) {
    return 'FINAL_SETTLEMENT'
  }
  if (summary.additionalChargesAmount > 0 && !summary.additionalChargesPaid) {
    return 'ADDITIONAL_CHARGES'
  }
  return 'ADVANCE_PAYMENT'
}

function getStageAmount(summary: ReservationPaymentSummary, purpose: PaymentPurpose): number {
  switch (purpose) {
    case 'ADVANCE_PAYMENT':
      return summary.advanceAmountDue
    case 'REMAINING_PICKUP':
      return summary.remainingPickupAmount
    case 'ADDITIONAL_CHARGES':
      return summary.additionalChargesAmount
    case 'FINAL_SETTLEMENT':
      return summary.finalAdditionalAmountDue
  }
}

export function ReservationPaymentsPage() {
  const { reservationId } = useParams<{ reservationId: string }>()
  const navigate = useNavigate()
  const { accessToken, user, logout } = useAuth()

  const isCustomer = Boolean(user?.roles.includes('CUSTOMER'))
  const isProviderOrAdmin = Boolean(
    user?.roles.includes('SHOP_OWNER') ||
      user?.roles.includes('INDIVIDUAL_LENDER') ||
      user?.roles.includes('ADMIN'),
  )

  const [reservation, setReservation] = useState<ReservationDetail | null>(null)
  const [summary, setSummary] = useState<ReservationPaymentSummary | null>(null)
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [pageError, setPageError] = useState<string | null>(null)
  const [banner, setBanner] = useState<{ kind: 'success' | 'error' | 'info'; message: string } | null>(
    null,
  )

  // Customer initiation form state
  const [selectedPurpose, setSelectedPurpose] = useState<PaymentPurpose>('ADVANCE_PAYMENT')
  const [selectedMethod, setSelectedMethod] = useState<PaymentMethod>('PAYHERE_ONLINE')
  const [initiating, setInitiating] = useState(false)
  const [activeCheckout, setActiveCheckout] = useState<PayHereCheckoutData | null>(null)
  const [activePendingTx, setActivePendingTx] = useState<PaymentTransaction | null>(null)

  // Provider physical confirmation form state (keyed by transaction ID)
  const [confirmingTxId, setConfirmingTxId] = useState<string | null>(null)
  const [confirmAmount, setConfirmAmount] = useState('')
  const [confirmReceiptRef, setConfirmReceiptRef] = useState('')
  const [confirmNotes, setConfirmNotes] = useState('')
  const [confirmErrors, setConfirmErrors] = useState<Record<string, string>>({})
  const [submittingConfirm, setSubmittingConfirm] = useState(false)

  const loadData = useCallback(
    async (isManualRefresh = false) => {
      if (!accessToken || !reservationId) return
      if (isManualRefresh) {
        setRefreshing(true)
      } else {
        setLoading(true)
      }
      setPageError(null)
      try {
        const [resDetail, paymentSummary] = await Promise.all([
          reservationApi.getReservationDetail(accessToken, reservationId),
          getReservationPayments(accessToken, reservationId),
        ])
        setReservation(resDetail)
        setSummary(paymentSummary)
        setSelectedPurpose(pickDefaultPurpose(paymentSummary))
        if (!paymentSummary.onlinePaymentEnabled && paymentSummary.payAtShopEnabled) {
          setSelectedMethod('PAY_AT_SHOP')
        } else if (paymentSummary.onlinePaymentEnabled) {
          setSelectedMethod('PAYHERE_ONLINE')
        }
      } catch (err) {
        if (err instanceof ApiError) {
          if (err.status === 401) {
            logout(err.message)
            navigate('/login', { replace: true })
            return
          }
          setPageError(err.message)
        } else {
          setPageError('Unable to load reservation payment details.')
        }
      } finally {
        setLoading(false)
        setRefreshing(false)
      }
    },
    [accessToken, reservationId, logout, navigate],
  )

  useEffect(() => {
    void loadData(false)
  }, [loadData])

  const handleInitiate = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!accessToken || !reservationId || !summary || initiating) return

    if (selectedMethod === 'PAY_AT_SHOP' && !summary.payAtShopEnabled) {
      setBanner({
        kind: 'error',
        message: 'Pay-at-shop is disabled by this provider. Please choose online payment.',
      })
      return
    }
    if (selectedMethod === 'PAYHERE_ONLINE' && !summary.onlinePaymentEnabled) {
      setBanner({
        kind: 'error',
        message: 'Online payment is disabled by this provider. Please choose Pay at Shop.',
      })
      return
    }

    setInitiating(true)
    setBanner(null)
    setActiveCheckout(null)

    try {
      const result = await initiatePayment(accessToken, {
        reservationId,
        paymentPurpose: selectedPurpose,
        paymentMethod: selectedMethod,
      })
      setActivePendingTx(result.transaction)
      if (result.payHereCheckout) {
        setActiveCheckout(result.payHereCheckout)
        setBanner({
          kind: 'info',
          message:
            'PayHere Sandbox checkout is ready. Payment remains Pending Verification until the server verifies PayHere’s callback.',
        })
      } else {
        setBanner({
          kind: 'info',
          message:
            'Pay-at-shop payment recorded as Pending Verification. An authorized provider must confirm receipt at the shop counter.',
        })
      }
      await loadData(true)
    } catch (err) {
      if (err instanceof ApiError) {
        if (err.status === 401) {
          logout(err.message)
          navigate('/login', { replace: true })
          return
        }
        setBanner({ kind: 'error', message: err.message })
      } else {
        setBanner({ kind: 'error', message: 'Unable to initiate payment. Please try again.' })
      }
    } finally {
      setInitiating(false)
    }
  }

  const startConfirming = (tx: PaymentTransaction) => {
    setConfirmingTxId(tx.id)
    setConfirmAmount(tx.amount.toFixed(2))
    setConfirmReceiptRef('')
    setConfirmNotes('')
    setConfirmErrors({})
    setBanner(null)
  }

  const handleConfirmPhysical = async (event: FormEvent<HTMLFormElement>, tx: PaymentTransaction) => {
    event.preventDefault()
    if (!accessToken || submittingConfirm) return

    const parsedAmount = Number(confirmAmount)
    const errors: Record<string, string> = {}
    if (!Number.isFinite(parsedAmount) || parsedAmount <= 0) {
      errors.confirmedAmount = 'Confirmed amount must be greater than zero.'
    } else if (Math.abs(parsedAmount - tx.amount) > 0.001) {
      errors.confirmedAmount = `Partial or mismatched amounts are not supported; exact amount due is ${formatCurrency(tx.amount)}.`
    }
    if (Object.keys(errors).length > 0) {
      setConfirmErrors(errors)
      return
    }

    setSubmittingConfirm(true)
    setConfirmErrors({})
    setBanner(null)
    try {
      const confirmed = await confirmPhysicalPayment(accessToken, {
        transactionId: tx.id,
        confirmedAmount: parsedAmount,
        currency: tx.currency,
        receiptReference: confirmReceiptRef.trim() || undefined,
        notes: confirmNotes.trim() || undefined,
      })
      setConfirmingTxId(null)
      setBanner({
        kind: 'success',
        message: `Physical payment ${confirmed.internalReference} confirmed for ${formatCurrency(confirmed.amount)}.`,
      })
      await loadData(true)
    } catch (err) {
      if (err instanceof ApiError) {
        if (err.status === 401) {
          logout(err.message)
          navigate('/login', { replace: true })
          return
        }
        if (err.fieldErrors) {
          setConfirmErrors(err.fieldErrors)
        }
        setBanner({ kind: 'error', message: err.message })
      } else {
        setBanner({ kind: 'error', message: 'Unable to confirm physical payment.' })
      }
    } finally {
      setSubmittingConfirm(false)
    }
  }

  const pendingPhysicalTxs =
    summary?.transactions.filter(
      (t) => t.paymentMethod === 'PAY_AT_SHOP' && t.status === 'PENDING',
    ) ?? []

  return (
    <section className="dashboard-card" aria-labelledby="reservation-payments-heading">
      <div className="dashboard-header">
        <p className="eyebrow">PAYMENTS &amp; TRANSACTIONS</p>
        <div className="shop-detail-head">
          <div>
            <h1 id="reservation-payments-heading" className="dashboard-title">
              Reservation Payments
              {reservation ? ` · ${reservation.reservationReference}` : ''}
            </h1>
            <p className="dashboard-summary">
              All payable amounts are authoritative values computed by the backend from your
              reservation charge breakdown and settlement records.
            </p>
          </div>
          <div className="shop-detail-actions">
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => void loadData(true)}
              disabled={loading || refreshing}
            >
              {refreshing ? 'Refreshing...' : 'Refresh payment status'}
            </button>
            {reservationId && (
              <Link
                to={`/reservations/${reservationId}/settlement`}
                className="btn btn-secondary btn-sm"
              >
                Pricing &amp; settlement
              </Link>
            )}
            <Link
              to={isCustomer ? '/reservations' : '/provider/reservations'}
              className="btn btn-secondary btn-sm"
            >
              Back to reservations
            </Link>
          </div>
        </div>
      </div>

      {banner && (
        <div
          className={`alert alert-${banner.kind}`}
          role={banner.kind === 'error' ? 'alert' : 'status'}
        >
          {banner.message}
        </div>
      )}

      {loading && (
        <p className="loading-state" role="status">
          Loading reservation payment summary...
        </p>
      )}

      {!loading && pageError && (
        <div className="alert alert-error" role="alert">
          <p>{pageError}</p>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => void loadData(false)}
          >
            Retry
          </button>
        </div>
      )}

      {!loading && !pageError && summary && reservation && (
        <>
          <div className="account-panel">
            <div className="shop-detail-head">
              <div className="shop-detail-title-row">
                <h2 className="panel-title">Authoritative Charge &amp; Payment Status</h2>
                <span className={reservationStatusPillClass(summary.reservationStatus)}>
                  {RESERVATION_STATUS_LABELS[summary.reservationStatus]}
                </span>
              </div>
              <p className="field-hint">
                Total verified paid: <strong>{formatCurrency(summary.totalVerifiedPaid)}</strong>
              </p>
            </div>

            <dl className="account-details shop-details-grid">
              <div>
                <dt>Rental subtotal</dt>
                <dd>{formatCurrency(summary.rentalSubtotal)}</dd>
              </div>
              <div>
                <dt>Advance payment due</dt>
                <dd>
                  {formatCurrency(summary.advanceAmountDue)}{' '}
                  {summary.advancePaid && (
                    <span className="status-pill status-approved">Paid</span>
                  )}
                </dd>
              </div>
              <div>
                <dt>Remaining pickup amount</dt>
                <dd>
                  {formatCurrency(summary.remainingPickupAmount)}{' '}
                  {summary.remainingPickupPaid && (
                    <span className="status-pill status-approved">Paid</span>
                  )}
                </dd>
              </div>
              <div>
                <dt>Additional charges</dt>
                <dd>
                  {formatCurrency(summary.additionalChargesAmount)}{' '}
                  {summary.additionalChargesPaid && (
                    <span className="status-pill status-approved">Paid</span>
                  )}
                </dd>
              </div>
              <div>
                <dt>Refundable security deposit (held separately)</dt>
                <dd>{formatCurrency(summary.refundableDeposit)}</dd>
              </div>
              <div>
                <dt>Final settlement additional due</dt>
                <dd>
                  {formatCurrency(summary.finalAdditionalAmountDue)}{' '}
                  {summary.finalSettlementPaid && (
                    <span className="status-pill status-approved">Paid</span>
                  )}
                </dd>
              </div>
              {summary.finalRefundableAmount > 0 && (
                <div className="detail-span-full">
                  <dt>Estimated refundable settlement balance (not yet disbursed)</dt>
                  <dd>
                    <strong>{formatCurrency(summary.finalRefundableAmount)}</strong>
                    <span className="field-hint">
                      {' '}
                      — Refundable amounts shown from Issue #12 settlement are calculated balances
                      and are not treated as automated bank refunds.
                    </span>
                  </dd>
                </div>
              )}
            </dl>
          </div>

          {isCustomer && summary.reservationStatus !== 'CANCELLED' && (
            <div className="account-panel">
              <h2 className="panel-title">Make a Payment</h2>
              <p className="field-hint">
                Choose the payment stage and an allowed payment method. Online checkout redirects to
                PayHere Sandbox; payment status updates only after verified backend confirmation.
              </p>

              <form className="auth-form" onSubmit={handleInitiate} noValidate>
                <div className="form-grid-two">
                  <div className="field-group">
                    <label className="field-label" htmlFor="payment-purpose">
                      Payment stage
                    </label>
                    <select
                      id="payment-purpose"
                      className="field-input"
                      value={selectedPurpose}
                      onChange={(e) => setSelectedPurpose(e.target.value as PaymentPurpose)}
                      disabled={initiating}
                    >
                      <option value="ADVANCE_PAYMENT">
                        Advance Payment ({formatCurrency(summary.advanceAmountDue)}
                        {summary.advancePaid ? ' — Paid' : ''})
                      </option>
                      <option value="REMAINING_PICKUP">
                        Remaining Pickup Payment ({formatCurrency(summary.remainingPickupAmount)}
                        {summary.remainingPickupPaid ? ' — Paid' : ''})
                      </option>
                      <option value="ADDITIONAL_CHARGES">
                        Additional Charges ({formatCurrency(summary.additionalChargesAmount)}
                        {summary.additionalChargesPaid ? ' — Paid' : ''})
                      </option>
                      <option value="FINAL_SETTLEMENT">
                        Final Settlement ({formatCurrency(summary.finalAdditionalAmountDue)}
                        {summary.finalSettlementPaid ? ' — Paid' : ''})
                      </option>
                    </select>
                  </div>

                  <div className="field-group">
                    <label className="field-label" htmlFor="payment-method">
                      Payment method
                    </label>
                    <select
                      id="payment-method"
                      className="field-input"
                      value={selectedMethod}
                      onChange={(e) => setSelectedMethod(e.target.value as PaymentMethod)}
                      disabled={initiating}
                    >
                      {summary.onlinePaymentEnabled && (
                        <option value="PAYHERE_ONLINE">
                          {PAYMENT_METHOD_LABELS.PAYHERE_ONLINE}
                        </option>
                      )}
                      {summary.payAtShopEnabled && (
                        <option value="PAY_AT_SHOP">{PAYMENT_METHOD_LABELS.PAY_AT_SHOP}</option>
                      )}
                    </select>
                    {!summary.payAtShopEnabled && (
                      <p className="field-hint">
                        Pay-at-shop is disabled by this provider; only online payment is available.
                      </p>
                    )}
                  </div>
                </div>

                <div className="settlement-preview-row">
                  <span>
                    Authoritative payable amount for{' '}
                    <strong>{PAYMENT_PURPOSE_LABELS[selectedPurpose]}</strong>:
                  </span>{' '}
                  <strong>
                    {formatCurrency(getStageAmount(summary, selectedPurpose))} ({summary.currency})
                  </strong>
                </div>

                <div className="panel-actions">
                  <button
                    type="submit"
                    className="btn btn-primary"
                    disabled={
                      initiating || getStageAmount(summary, selectedPurpose) <= 0
                    }
                  >
                    {initiating
                      ? 'Initiating payment...'
                      : selectedMethod === 'PAYHERE_ONLINE'
                        ? 'Initiate PayHere Sandbox checkout'
                        : 'Select Pay at Shop'}
                  </button>
                </div>
              </form>

              {activeCheckout && activePendingTx && (
                <div className="condition-summary-block" aria-live="polite">
                  <h3 className="panel-title">Proceed to PayHere Sandbox</h3>
                  <p className="field-hint">
                    Transaction reference: <strong>{activeCheckout.orderId}</strong> · Amount:{' '}
                    <strong>
                      {activeCheckout.currency} {activeCheckout.amount}
                    </strong>
                    . Submitting below opens PayHere Sandbox Checkout. Never close until redirected,
                    and verify final status via the backend after returning.
                  </p>
                  <form method="POST" action={activeCheckout.checkoutUrl}>
                    <input type="hidden" name="merchant_id" value={activeCheckout.merchantId} />
                    <input type="hidden" name="return_url" value={activeCheckout.returnUrl} />
                    <input type="hidden" name="cancel_url" value={activeCheckout.cancelUrl} />
                    <input type="hidden" name="notify_url" value={activeCheckout.notifyUrl} />
                    <input type="hidden" name="order_id" value={activeCheckout.orderId} />
                    <input type="hidden" name="items" value={activeCheckout.items} />
                    <input type="hidden" name="currency" value={activeCheckout.currency} />
                    <input type="hidden" name="amount" value={activeCheckout.amount} />
                    <input type="hidden" name="first_name" value={activeCheckout.firstName} />
                    <input type="hidden" name="last_name" value={activeCheckout.lastName} />
                    <input type="hidden" name="email" value={activeCheckout.email} />
                    <input type="hidden" name="phone" value={activeCheckout.phone} />
                    <input type="hidden" name="address" value={activeCheckout.address} />
                    <input type="hidden" name="city" value={activeCheckout.city} />
                    <input type="hidden" name="country" value={activeCheckout.country} />
                    <input type="hidden" name="hash" value={activeCheckout.hash} />
                    <input type="hidden" name="custom_1" value={activeCheckout.custom1} />
                    <input type="hidden" name="custom_2" value={activeCheckout.custom2} />
                    <button type="submit" className="btn btn-primary">
                      Continue to PayHere Sandbox ({activeCheckout.currency} {activeCheckout.amount})
                    </button>
                  </form>
                </div>
              )}
            </div>
          )}

          {isProviderOrAdmin && pendingPhysicalTxs.length > 0 && (
            <div className="account-panel">
              <h2 className="panel-title">Pending Pay-at-Shop Confirmations</h2>
              <p className="field-hint">
                Verify physical payment received at your shop counter before confirming. Partial
                amounts are not accepted.
              </p>

              {pendingPhysicalTxs.map((tx) => (
                <div key={tx.id} className="condition-summary-block">
                  <div className="shop-detail-head">
                    <div>
                      <strong>{tx.internalReference}</strong> ·{' '}
                      {PAYMENT_PURPOSE_LABELS[tx.paymentPurpose]} ·{' '}
                      <strong>{formatCurrency(tx.amount)}</strong>
                    </div>
                    {confirmingTxId !== tx.id && (
                      <button
                        type="button"
                        className="btn btn-primary btn-sm"
                        onClick={() => startConfirming(tx)}
                      >
                        Confirm physical payment
                      </button>
                    )}
                  </div>

                  {confirmingTxId === tx.id && (
                    <form
                      className="auth-form"
                      onSubmit={(e) => void handleConfirmPhysical(e, tx)}
                      noValidate
                    >
                      <div className="form-grid-two">
                        <div className="field-group">
                          <label className="field-label" htmlFor={`confirm-amount-${tx.id}`}>
                            Confirmed amount ({tx.currency})
                          </label>
                          <input
                            id={`confirm-amount-${tx.id}`}
                            type="number"
                            step="0.01"
                            className="field-input"
                            value={confirmAmount}
                            onChange={(e) => setConfirmAmount(e.target.value)}
                            disabled={submittingConfirm}
                          />
                          {confirmErrors.confirmedAmount && (
                            <p className="field-error" role="alert">
                              {confirmErrors.confirmedAmount}
                            </p>
                          )}
                        </div>
                        <div className="field-group">
                          <label className="field-label" htmlFor={`confirm-receipt-${tx.id}`}>
                            Receipt reference <span className="field-optional">(optional)</span>
                          </label>
                          <input
                            id={`confirm-receipt-${tx.id}`}
                            type="text"
                            className="field-input"
                            value={confirmReceiptRef}
                            onChange={(e) => setConfirmReceiptRef(e.target.value)}
                            placeholder="e.g. RCP-2026-001"
                            disabled={submittingConfirm}
                          />
                        </div>
                      </div>
                      <div className="field-group">
                        <label className="field-label" htmlFor={`confirm-notes-${tx.id}`}>
                          Confirmation notes <span className="field-optional">(optional)</span>
                        </label>
                        <input
                          id={`confirm-notes-${tx.id}`}
                          type="text"
                          className="field-input"
                          value={confirmNotes}
                          onChange={(e) => setConfirmNotes(e.target.value)}
                          placeholder="Cash or card terminal receipt note..."
                          disabled={submittingConfirm}
                        />
                      </div>
                      <div className="panel-actions">
                        <button
                          type="submit"
                          className="btn btn-primary btn-sm"
                          disabled={submittingConfirm}
                        >
                          {submittingConfirm ? 'Confirming...' : 'Record confirmed payment'}
                        </button>
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => setConfirmingTxId(null)}
                          disabled={submittingConfirm}
                        >
                          Cancel
                        </button>
                      </div>
                    </form>
                  )}
                </div>
              ))}
            </div>
          )}

          <div className="account-panel">
            <h2 className="panel-title">Transaction History</h2>
            {summary.transactions.length === 0 ? (
              <p className="empty-state">
                No payment transactions have been recorded for this reservation yet.
              </p>
            ) : (
              <div className="comparison-table-wrap">
                <table className="comparison-table">
                  <thead>
                    <tr>
                      <th scope="col">Reference</th>
                      <th scope="col">Stage</th>
                      <th scope="col">Method</th>
                      <th scope="col">Amount</th>
                      <th scope="col">Status</th>
                      <th scope="col">Attempts</th>
                      <th scope="col">Date &amp; Audit</th>
                    </tr>
                  </thead>
                  <tbody>
                    {summary.transactions.map((tx) => (
                      <tr key={tx.id}>
                        <td>
                          <strong>{tx.internalReference}</strong>
                          {tx.externalGatewayReference && (
                            <div className="field-hint">
                              Gateway ref: {tx.externalGatewayReference}
                            </div>
                          )}
                        </td>
                        <td>{PAYMENT_PURPOSE_LABELS[tx.paymentPurpose]}</td>
                        <td>{PAYMENT_METHOD_LABELS[tx.paymentMethod]}</td>
                        <td>{formatCurrency(tx.amount)}</td>
                        <td>
                          <span className={paymentStatusPillClass(tx.status)}>
                            {PAYMENT_STATUS_LABELS[tx.status]}
                          </span>
                          {tx.failureReason && (
                            <div className="field-hint">{tx.failureReason}</div>
                          )}
                        </td>
                        <td>{tx.attempts.length}</td>
                        <td>
                          <div>{new Date(tx.createdAt).toLocaleString()}</div>
                          {tx.physicalConfirmation && (
                            <div className="field-hint">
                              Confirmed by {tx.physicalConfirmation.confirmedByName}
                              {tx.physicalConfirmation.receiptReference
                                ? ` · Receipt ${tx.physicalConfirmation.receiptReference}`
                                : ''}
                            </div>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </>
      )}
    </section>
  )
}
