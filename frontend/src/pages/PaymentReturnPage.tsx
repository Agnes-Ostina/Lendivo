import { useCallback, useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { useAuth } from '../context/useAuth'
import { getPaymentTransaction } from '../services/paymentApi'
import { ApiError } from '../types/auth'
import { formatCurrency } from '../types/catalogue'
import {
  PAYMENT_PURPOSE_LABELS,
  PAYMENT_STATUS_LABELS,
  paymentStatusPillClass,
  type PaymentTransaction,
} from '../types/payment'

interface PaymentReturnPageProps {
  mode: 'return' | 'cancel'
}

/**
 * UX-only PayHere return / cancel landing page.
 * NEVER marks or treats a payment as successful from URL query parameters alone;
 * strictly queries the backend transaction state when an authenticated session is available.
 */
export function PaymentReturnPage({ mode }: PaymentReturnPageProps) {
  const [searchParams] = useSearchParams()
  const paymentId = searchParams.get('paymentId')
  const reservationId = searchParams.get('reservationId')
  const { isAuthenticated, accessToken } = useAuth()

  const [transaction, setTransaction] = useState<PaymentTransaction | null>(null)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const checkBackendStatus = useCallback(async () => {
    if (!isAuthenticated || !accessToken || !paymentId) return
    setLoading(true)
    setError(null)
    try {
      const tx = await getPaymentTransaction(accessToken, paymentId)
      setTransaction(tx)
    } catch (err) {
      setError(
        err instanceof ApiError
          ? err.message
          : 'Unable to retrieve backend payment verification status right now.',
      )
    } finally {
      setLoading(false)
    }
  }, [isAuthenticated, accessToken, paymentId])

  useEffect(() => {
    void checkBackendStatus()
  }, [checkBackendStatus])

  return (
    <section className="dashboard-card" aria-labelledby="payment-return-heading">
      <div className="dashboard-header">
        <p className="eyebrow">PAYHERE SANDBOX RETURN</p>
        <h1 id="payment-return-heading" className="dashboard-title">
          {mode === 'cancel' ? 'Checkout Cancelled' : 'Awaiting Backend Payment Verification'}
        </h1>
        <p className="dashboard-summary">
          {mode === 'cancel'
            ? 'You returned from PayHere Sandbox before completing checkout. No payment is marked successful without verified server-side confirmation.'
            : 'Returning from PayHere does not confirm a payment on its own. Lendivo updates your reservation only after verifying PayHere’s server-to-server callback.'}
        </p>
      </div>

      {!isAuthenticated && (
        <div className="alert alert-info" role="status">
          Because Lendivo stores your session strictly in memory, returning from an external payment
          page requires signing in again to inspect your verified backend payment status.
        </div>
      )}

      {loading && (
        <p className="loading-state" role="status">
          Checking verified payment status with Lendivo backend...
        </p>
      )}

      {error && (
        <div className="alert alert-error" role="alert">
          {error}
        </div>
      )}

      {transaction && (
        <div className="account-panel">
          <div className="shop-detail-title-row">
            <h2 className="panel-title">{transaction.internalReference}</h2>
            <span className={paymentStatusPillClass(transaction.status)}>
              {PAYMENT_STATUS_LABELS[transaction.status]}
            </span>
          </div>
          <dl className="account-details">
            <div>
              <dt>Payment stage</dt>
              <dd>{PAYMENT_PURPOSE_LABELS[transaction.paymentPurpose]}</dd>
            </div>
            <div>
              <dt>Amount</dt>
              <dd>{formatCurrency(transaction.amount)}</dd>
            </div>
            <div>
              <dt>Verified status</dt>
              <dd>{PAYMENT_STATUS_LABELS[transaction.status]}</dd>
            </div>
          </dl>
          {transaction.status === 'PENDING' && (
            <p className="field-hint">
              Payment is still awaiting server-side callback verification. Click Refresh below in a
              few seconds.
            </p>
          )}
        </div>
      )}

      <div className="panel-actions">
        {isAuthenticated && paymentId && (
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => void checkBackendStatus()}
            disabled={loading}
          >
            {loading ? 'Checking...' : 'Refresh verified status'}
          </button>
        )}
        {isAuthenticated && reservationId ? (
          <Link to={`/reservations/${reservationId}/payments`} className="btn btn-secondary">
            View reservation payments
          </Link>
        ) : (
          <Link to="/login" className="btn btn-primary">
            Sign in to check reservation payments
          </Link>
        )}
      </div>
    </section>
  )
}
