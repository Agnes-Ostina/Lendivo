import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/useAuth'
import {
  confirmPhysicalPayment,
  getProviderPaymentSettings,
  listProviderPaymentHistory,
  updateProviderPaymentSettings,
} from '../services/paymentApi'
import { ApiError } from '../types/auth'
import { formatCurrency } from '../types/catalogue'
import {
  PAYMENT_METHOD_LABELS,
  PAYMENT_PURPOSE_LABELS,
  PAYMENT_STATUS_LABELS,
  paymentStatusPillClass,
  type PaymentMethod,
  type PaymentStatus,
  type PaymentTransaction,
  type ProviderPaymentSettings,
} from '../types/payment'

export function ProviderPaymentsPage() {
  const navigate = useNavigate()
  const { accessToken, user, logout } = useAuth()
  const isAdmin = Boolean(user?.roles.includes('ADMIN'))

  const [settings, setSettings] = useState<ProviderPaymentSettings | null>(null)
  const [onlineEnabled, setOnlineEnabled] = useState(true)
  const [payAtShopEnabled, setPayAtShopEnabled] = useState(false)
  const [savingSettings, setSavingSettings] = useState(false)
  const [settingsMissingProfile, setSettingsMissingProfile] = useState(false)

  const [transactions, setTransactions] = useState<PaymentTransaction[]>([])
  const [statusFilter, setStatusFilter] = useState<PaymentStatus | 'ALL'>('ALL')
  const [methodFilter, setMethodFilter] = useState<PaymentMethod | 'ALL'>('ALL')
  const [loading, setLoading] = useState(true)
  const [pageError, setPageError] = useState<string | null>(null)
  const [banner, setBanner] = useState<{ kind: 'success' | 'error' | 'info'; message: string } | null>(
    null,
  )

  const [confirmingTxId, setConfirmingTxId] = useState<string | null>(null)
  const [confirmAmount, setConfirmAmount] = useState('')
  const [confirmReceiptRef, setConfirmReceiptRef] = useState('')
  const [confirmNotes, setConfirmNotes] = useState('')
  const [confirmError, setConfirmError] = useState<string | null>(null)
  const [submittingConfirm, setSubmittingConfirm] = useState(false)

  const loadWorkspace = useCallback(async () => {
    if (!accessToken) return
    setLoading(true)
    setPageError(null)
    try {
      const historyPromise = listProviderPaymentHistory(accessToken, {
        status: statusFilter,
        paymentMethod: methodFilter,
      })

      if (!isAdmin) {
        try {
          const loadedSettings = await getProviderPaymentSettings(accessToken)
          setSettings(loadedSettings)
          setOnlineEnabled(loadedSettings.onlinePaymentEnabled)
          setPayAtShopEnabled(loadedSettings.payAtShopEnabled)
          setSettingsMissingProfile(false)
        } catch (err) {
          if (err instanceof ApiError && err.status === 404) {
            setSettingsMissingProfile(true)
          } else {
            throw err
          }
        }
      }

      const history = await historyPromise
      setTransactions(history)
    } catch (err) {
      if (err instanceof ApiError) {
        if (err.status === 401) {
          logout(err.message)
          navigate('/login', { replace: true })
          return
        }
        setPageError(err.message)
      } else {
        setPageError('Unable to load provider payment management workspace.')
      }
    } finally {
      setLoading(false)
    }
  }, [accessToken, isAdmin, statusFilter, methodFilter, logout, navigate])

  useEffect(() => {
    void loadWorkspace()
  }, [loadWorkspace])

  const handleSaveSettings = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!accessToken || savingSettings) return

    if (!onlineEnabled && !payAtShopEnabled) {
      setBanner({
        kind: 'error',
        message: 'At least one payment method must remain enabled.',
      })
      return
    }

    setSavingSettings(true)
    setBanner(null)
    try {
      const updated = await updateProviderPaymentSettings(accessToken, {
        providerProfileId: settings?.providerProfileId,
        onlinePaymentEnabled: onlineEnabled,
        payAtShopEnabled,
      })
      setSettings(updated)
      setBanner({
        kind: 'success',
        message: 'Provider payment method settings updated.',
      })
    } catch (err) {
      if (err instanceof ApiError) {
        if (err.status === 401) {
          logout(err.message)
          navigate('/login', { replace: true })
          return
        }
        setBanner({ kind: 'error', message: err.message })
      } else {
        setBanner({ kind: 'error', message: 'Unable to save payment settings.' })
      }
    } finally {
      setSavingSettings(false)
    }
  }

  const startConfirm = (tx: PaymentTransaction) => {
    setConfirmingTxId(tx.id)
    setConfirmAmount(tx.amount.toFixed(2))
    setConfirmReceiptRef('')
    setConfirmNotes('')
    setConfirmError(null)
    setBanner(null)
  }

  const handleConfirm = async (event: FormEvent<HTMLFormElement>, tx: PaymentTransaction) => {
    event.preventDefault()
    if (!accessToken || submittingConfirm) return

    const parsedAmount = Number(confirmAmount)
    if (!Number.isFinite(parsedAmount) || parsedAmount <= 0) {
      setConfirmError('Confirmed amount must be greater than zero.')
      return
    }
    if (Math.abs(parsedAmount - tx.amount) > 0.001) {
      setConfirmError(
        `Confirmed amount must exactly match ${formatCurrency(tx.amount)}. Partial physical payments are not supported.`,
      )
      return
    }

    setSubmittingConfirm(true)
    setConfirmError(null)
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
        message: `Confirmed physical payment ${confirmed.internalReference} (${formatCurrency(confirmed.amount)}).`,
      })
      await loadWorkspace()
    } catch (err) {
      if (err instanceof ApiError) {
        if (err.status === 401) {
          logout(err.message)
          navigate('/login', { replace: true })
          return
        }
        setConfirmError(err.message)
      } else {
        setConfirmError('Unable to confirm physical payment.')
      }
    } finally {
      setSubmittingConfirm(false)
    }
  }

  const pendingPhysical = transactions.filter(
    (t) => t.paymentMethod === 'PAY_AT_SHOP' && t.status === 'PENDING',
  )

  return (
    <section className="dashboard-card" aria-labelledby="provider-payments-heading">
      <div className="dashboard-header">
        <p className="eyebrow">PROVIDER PAYMENTS</p>
        <h1 id="provider-payments-heading" className="dashboard-title">
          Payment Methods &amp; Transaction History
        </h1>
        <p className="dashboard-summary">
          Configure whether customers may pay online via PayHere Sandbox or physically at your shop,
          confirm pending physical receipts, and review reservation transaction records.
        </p>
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
          Loading provider payment workspace...
        </p>
      )}

      {!loading && pageError && (
        <div className="alert alert-error" role="alert">
          <p>{pageError}</p>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => void loadWorkspace()}
          >
            Retry
          </button>
        </div>
      )}

      {!loading && !pageError && (
        <>
          {!isAdmin && (
            <div className="account-panel">
              <h2 className="panel-title">Allowed Payment Methods</h2>
              {settingsMissingProfile ? (
                <p className="field-hint">
                  Complete your <Link to="/provider/onboarding">provider onboarding profile</Link>{' '}
                  to configure payment methods.
                </p>
              ) : (
                <form className="auth-form" onSubmit={handleSaveSettings} noValidate>
                  <div className="form-grid-two">
                    <label className="checkbox-row">
                      <input
                        type="checkbox"
                        checked={onlineEnabled}
                        onChange={(e) => setOnlineEnabled(e.target.checked)}
                        disabled={savingSettings}
                      />
                      <span>Enable Online Payment (PayHere Sandbox)</span>
                    </label>
                    <label className="checkbox-row">
                      <input
                        type="checkbox"
                        checked={payAtShopEnabled}
                        onChange={(e) => setPayAtShopEnabled(e.target.checked)}
                        disabled={savingSettings}
                      />
                      <span>Enable Pay at Shop (Physical Counter Confirmation)</span>
                    </label>
                  </div>
                  <div className="panel-actions">
                    <button
                      type="submit"
                      className="btn btn-primary btn-sm"
                      disabled={savingSettings}
                    >
                      {savingSettings ? 'Saving settings...' : 'Save payment settings'}
                    </button>
                  </div>
                </form>
              )}
            </div>
          )}

          {pendingPhysical.length > 0 && (
            <div className="account-panel">
              <h2 className="panel-title">
                Pending Physical Payments ({pendingPhysical.length})
              </h2>
              {pendingPhysical.map((tx) => (
                <div key={tx.id} className="condition-summary-block">
                  <div className="shop-detail-head">
                    <div>
                      <strong>{tx.internalReference}</strong> · {tx.reservationReference} ·{' '}
                      {tx.customerName} · {PAYMENT_PURPOSE_LABELS[tx.paymentPurpose]} ·{' '}
                      <strong>{formatCurrency(tx.amount)}</strong>
                    </div>
                    {confirmingTxId !== tx.id && (
                      <button
                        type="button"
                        className="btn btn-primary btn-sm"
                        onClick={() => startConfirm(tx)}
                      >
                        Confirm physical payment
                      </button>
                    )}
                  </div>

                  {confirmingTxId === tx.id && (
                    <form
                      className="auth-form"
                      onSubmit={(e) => void handleConfirm(e, tx)}
                      noValidate
                    >
                      <div className="form-grid-two">
                        <div className="field-group">
                          <label className="field-label" htmlFor={`prov-confirm-amt-${tx.id}`}>
                            Confirmed amount ({tx.currency})
                          </label>
                          <input
                            id={`prov-confirm-amt-${tx.id}`}
                            type="number"
                            step="0.01"
                            className="field-input"
                            value={confirmAmount}
                            onChange={(e) => setConfirmAmount(e.target.value)}
                            disabled={submittingConfirm}
                          />
                        </div>
                        <div className="field-group">
                          <label className="field-label" htmlFor={`prov-confirm-rcp-${tx.id}`}>
                            Receipt reference <span className="field-optional">(optional)</span>
                          </label>
                          <input
                            id={`prov-confirm-rcp-${tx.id}`}
                            type="text"
                            className="field-input"
                            value={confirmReceiptRef}
                            onChange={(e) => setConfirmReceiptRef(e.target.value)}
                            disabled={submittingConfirm}
                          />
                        </div>
                      </div>
                      <div className="field-group">
                        <label className="field-label" htmlFor={`prov-confirm-notes-${tx.id}`}>
                          Notes <span className="field-optional">(optional)</span>
                        </label>
                        <input
                          id={`prov-confirm-notes-${tx.id}`}
                          type="text"
                          className="field-input"
                          value={confirmNotes}
                          onChange={(e) => setConfirmNotes(e.target.value)}
                          disabled={submittingConfirm}
                        />
                      </div>
                      {confirmError && (
                        <p className="field-error" role="alert">
                          {confirmError}
                        </p>
                      )}
                      <div className="panel-actions">
                        <button
                          type="submit"
                          className="btn btn-primary btn-sm"
                          disabled={submittingConfirm}
                        >
                          {submittingConfirm ? 'Confirming...' : 'Confirm receipt'}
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
            <div className="shop-detail-head">
              <h2 className="panel-title">Reservation Payment History</h2>
              <div className="shop-detail-actions">
                <label className="field-label" htmlFor="provider-payment-status-filter">
                  Status
                </label>
                <select
                  id="provider-payment-status-filter"
                  className="field-input"
                  value={statusFilter}
                  onChange={(e) => setStatusFilter(e.target.value as PaymentStatus | 'ALL')}
                >
                  <option value="ALL">All statuses</option>
                  <option value="PENDING">Pending Verification</option>
                  <option value="SUCCEEDED">Succeeded</option>
                  <option value="FAILED">Failed</option>
                  <option value="CANCELLED">Cancelled</option>
                </select>
                <label className="field-label" htmlFor="provider-payment-method-filter">
                  Method
                </label>
                <select
                  id="provider-payment-method-filter"
                  className="field-input"
                  value={methodFilter}
                  onChange={(e) => setMethodFilter(e.target.value as PaymentMethod | 'ALL')}
                >
                  <option value="ALL">All methods</option>
                  <option value="PAYHERE_ONLINE">PayHere Sandbox</option>
                  <option value="PAY_AT_SHOP">Pay at Shop</option>
                </select>
              </div>
            </div>

            {transactions.length === 0 ? (
              <p className="empty-state">No payment transactions match the selected filters.</p>
            ) : (
              <div className="comparison-table-wrap">
                <table className="comparison-table">
                  <thead>
                    <tr>
                      <th scope="col">Reference</th>
                      <th scope="col">Reservation</th>
                      <th scope="col">Customer</th>
                      <th scope="col">Stage</th>
                      <th scope="col">Method</th>
                      <th scope="col">Amount</th>
                      <th scope="col">Status</th>
                      <th scope="col">Recorded</th>
                      <th scope="col">Actions</th>
                    </tr>
                  </thead>
                  <tbody>
                    {transactions.map((tx) => (
                      <tr key={tx.id}>
                        <td>
                          <strong>{tx.internalReference}</strong>
                          {tx.externalGatewayReference && (
                            <div className="field-hint">{tx.externalGatewayReference}</div>
                          )}
                        </td>
                        <td>{tx.reservationReference}</td>
                        <td>{tx.customerName}</td>
                        <td>{PAYMENT_PURPOSE_LABELS[tx.paymentPurpose]}</td>
                        <td>{PAYMENT_METHOD_LABELS[tx.paymentMethod]}</td>
                        <td>{formatCurrency(tx.amount)}</td>
                        <td>
                          <span className={paymentStatusPillClass(tx.status)}>
                            {PAYMENT_STATUS_LABELS[tx.status]}
                          </span>
                        </td>
                        <td>{new Date(tx.createdAt).toLocaleString()}</td>
                        <td>
                          <Link
                            to={`/reservations/${tx.reservationId}/payments`}
                            className="btn btn-secondary btn-sm"
                          >
                            View
                          </Link>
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
