import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/useAuth'
import { reservationApi } from '../services/reservationApi'
import { ApiError } from '../types/auth'
import { formatCurrency, RENTAL_RATE_UNIT_SHORT } from '../types/catalogue'
import { providerTypeLabel, type MarketplaceItemDetail } from '../types/marketplace'
import {
  addDaysIsoDate,
  getTodayIsoDate,
  type ItemAvailability,
  type ReservationDetail,
} from '../types/reservation'

interface AvailabilityBookingPanelProps {
  item: MarketplaceItemDetail
}

export function AvailabilityBookingPanel({ item }: AvailabilityBookingPanelProps) {
  const { isAuthenticated, accessToken, user, logout } = useAuth()
  const navigate = useNavigate()

  const isCustomer = user?.roles.includes('CUSTOMER') ?? false
  const today = getTodayIsoDate()

  const [startDate, setStartDate] = useState(addDaysIsoDate(today, 1))
  const [endDate, setEndDate] = useState(addDaysIsoDate(today, 3))
  const [quantityInput, setQuantityInput] = useState('1')

  const [validationError, setValidationError] = useState<string | null>(null)
  const [checking, setChecking] = useState(false)
  const [availability, setAvailability] = useState<ItemAvailability | null>(null)
  const [availabilityError, setAvailabilityError] = useState<string | null>(null)

  const [showConfirmStep, setShowConfirmStep] = useState(false)
  const [notes, setNotes] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [bookingError, setBookingError] = useState<string | null>(null)
  const [confirmedReservation, setConfirmedReservation] = useState<ReservationDetail | null>(null)

  const resetCheckedAvailability = () => {
    setAvailability(null)
    setAvailabilityError(null)
    setShowConfirmStep(false)
    setBookingError(null)
  }

  const validateInputs = (): { valid: boolean; quantity: number } => {
    const qty = Number(quantityInput)
    if (!startDate) {
      setValidationError('Please select a start date.')
      return { valid: false, quantity: 0 }
    }
    if (startDate < today) {
      setValidationError('Start date cannot be in the past.')
      return { valid: false, quantity: 0 }
    }
    if (!endDate) {
      setValidationError('Please select an end date.')
      return { valid: false, quantity: 0 }
    }
    if (endDate <= startDate) {
      setValidationError('End date must be after start date.')
      return { valid: false, quantity: 0 }
    }
    if (!Number.isInteger(qty) || qty < 1) {
      setValidationError('Quantity must be a whole number of at least 1.')
      return { valid: false, quantity: 0 }
    }
    setValidationError(null)
    return { valid: true, quantity: qty }
  }

  const handleCheckAvailability = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (checking) return

    const { valid, quantity } = validateInputs()
    if (!valid) {
      setAvailability(null)
      setShowConfirmStep(false)
      return
    }

    setChecking(true)
    setAvailabilityError(null)
    setBookingError(null)
    setShowConfirmStep(false)
    try {
      const result = await reservationApi.checkAvailability(item.id, startDate, endDate, quantity)
      setAvailability(result)
    } catch (err) {
      setAvailability(null)
      setAvailabilityError(
        err instanceof ApiError
          ? err.message
          : 'Unable to check availability. Please try again.',
      )
    } finally {
      setChecking(false)
    }
  }

  const handleConfirmReservation = async () => {
    if (!accessToken || !availability || !availability.available || submitting) {
      return
    }

    setSubmitting(true)
    setBookingError(null)
    try {
      const created = await reservationApi.createReservation(accessToken, {
        items: [{ rentalItemId: item.id, quantity: availability.requestedQuantity }],
        startDate: availability.startDate,
        endDate: availability.endDate,
        notes,
      })
      setConfirmedReservation(created)
      setShowConfirmStep(false)
      setAvailability(null)
    } catch (err) {
      if (err instanceof ApiError) {
        if (err.status === 401) {
          logout('Your session has expired. Please sign in again.')
          navigate('/login', { replace: true })
          return
        }
        setBookingError(err.message)
      } else {
        setBookingError('Unable to complete your reservation. Please try again.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  if (confirmedReservation) {
    return (
      <div className="booking-panel booking-confirmed" role="status">
        <p className="eyebrow">RESERVATION CONFIRMED</p>
        <h2 className="panel-title">Reference: {confirmedReservation.reservationReference}</h2>
        <p className="field-hint">
          Your reservation for <strong>{item.name}</strong> ({confirmedReservation.startDate} to{' '}
          {confirmedReservation.endDate}) is now <strong>Reserved</strong>.
        </p>
        <dl className="account-details">
          <div>
            <dt>Rental amount</dt>
            <dd>{formatCurrency(confirmedReservation.totalRentalAmount)}</dd>
          </div>
          <div>
            <dt>Refundable deposit</dt>
            <dd>{formatCurrency(confirmedReservation.totalDepositAmount)}</dd>
          </div>
          <div>
            <dt>Total estimated</dt>
            <dd>
              <strong>{formatCurrency(confirmedReservation.grandTotalAmount)}</strong>
            </dd>
          </div>
        </dl>
        <div className="panel-actions">
          <Link to="/reservations" className="btn btn-primary btn-sm">
            View my reservations
          </Link>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => {
              setConfirmedReservation(null)
              setNotes('')
            }}
          >
            Check another date
          </button>
        </div>
      </div>
    )
  }

  return (
    <div className="booking-panel">
      <h2 className="panel-title">Check availability &amp; reserve</h2>
      <p className="field-hint">
        Rental dates use half-open intervals [start, end) — return date is available for the next
        booking.
      </p>

      <form className="booking-form" onSubmit={handleCheckAvailability} noValidate>
        <div className="booking-inputs-grid">
          <div className="field-group">
            <label className="field-label" htmlFor="reserve-start-date">
              Start date
            </label>
            <input
              id="reserve-start-date"
              type="date"
              min={today}
              className="field-input"
              value={startDate}
              onChange={(e) => {
                setStartDate(e.target.value)
                resetCheckedAvailability()
              }}
              disabled={checking || submitting}
            />
          </div>

          <div className="field-group">
            <label className="field-label" htmlFor="reserve-end-date">
              End date
            </label>
            <input
              id="reserve-end-date"
              type="date"
              min={startDate || today}
              className="field-input"
              value={endDate}
              onChange={(e) => {
                setEndDate(e.target.value)
                resetCheckedAvailability()
              }}
              disabled={checking || submitting}
            />
          </div>

          <div className="field-group">
            <label className="field-label" htmlFor="reserve-quantity">
              Quantity
            </label>
            <input
              id="reserve-quantity"
              type="number"
              min="1"
              max={item.listedQuantity}
              step="1"
              className="field-input"
              value={quantityInput}
              onChange={(e) => {
                setQuantityInput(e.target.value)
                resetCheckedAvailability()
              }}
              disabled={checking || submitting}
            />
          </div>
        </div>

        {validationError && (
          <div className="alert alert-error" role="alert">
            {validationError}
          </div>
        )}

        {availabilityError && (
          <div className="alert alert-error" role="alert">
            {availabilityError}
          </div>
        )}

        <div className="panel-actions">
          <button type="submit" className="btn btn-secondary" disabled={checking || submitting}>
            {checking ? 'Checking availability...' : 'Check availability'}
          </button>
        </div>
      </form>

      {availability && (
        <div className="availability-result-box">
          {availability.available ? (
            <div className="alert alert-success" role="status">
              <strong>Available!</strong> {availability.availableQuantity} of{' '}
              {availability.totalQuantity} unit{availability.totalQuantity === 1 ? '' : 's'} free for{' '}
              {availability.startDate} to {availability.endDate} ({availability.rentalDays} day
              {availability.rentalDays === 1 ? '' : 's'}).
            </div>
          ) : availability.availableQuantity === 0 ? (
            <div className="alert alert-error" role="alert">
              <strong>Unavailable:</strong> All {availability.totalQuantity} unit
              {availability.totalQuantity === 1 ? '' : 's'} are already reserved during{' '}
              {availability.startDate} to {availability.endDate}.
            </div>
          ) : (
            <div className="alert alert-error" role="alert">
              <strong>Insufficient quantity:</strong> You requested {availability.requestedQuantity}
              , but only {availability.availableQuantity} unit
              {availability.availableQuantity === 1 ? '' : 's'} are available for those dates.
            </div>
          )}

          {availability.available && (
            <>
              <dl className="account-details">
                <div>
                  <dt>Rental duration</dt>
                  <dd>
                    {availability.rentalDays} day{availability.rentalDays === 1 ? '' : 's'}
                  </dd>
                </div>
                <div>
                  <dt>Rental subtotal</dt>
                  <dd>
                    {formatCurrency(availability.estimatedRentalAmount)} (
                    {formatCurrency(availability.unitRentalRate)} /{' '}
                    {RENTAL_RATE_UNIT_SHORT[availability.rentalRateUnit]} &times;{' '}
                    {availability.requestedQuantity})
                  </dd>
                </div>
                {availability.advanceAmountDue !== undefined && (
                  <div>
                    <dt>Advance due at reservation</dt>
                    <dd>{formatCurrency(availability.advanceAmountDue)}</dd>
                  </div>
                )}
                {availability.remainingPickupAmount !== undefined && (
                  <div>
                    <dt>Remaining due at pickup</dt>
                    <dd>{formatCurrency(availability.remainingPickupAmount)}</dd>
                  </div>
                )}
                <div>
                  <dt>Refundable security deposit</dt>
                  <dd>{formatCurrency(availability.estimatedDepositAmount)}</dd>
                </div>
                {availability.additionalChargesTotal !== undefined &&
                  availability.additionalChargesTotal > 0 && (
                    <div>
                      <dt>
                        Additional charges
                        {availability.additionalChargeDescription
                          ? ` (${availability.additionalChargeDescription})`
                          : ''}
                      </dt>
                      <dd>{formatCurrency(availability.additionalChargesTotal)}</dd>
                    </div>
                  )}
                <div>
                  <dt>Total estimated amount</dt>
                  <dd>
                    <strong>{formatCurrency(availability.estimatedTotalAmount)}</strong>
                  </dd>
                </div>
              </dl>
              {availability.lateFeeAmount !== undefined && availability.lateFeeAmount > 0 && (
                <p className="field-hint">
                  Late return fee policy: {formatCurrency(availability.lateFeeAmount)} per late{' '}
                  {availability.lateFeeUnit === 'HOURLY' ? 'hour' : 'day'} (partial overdue periods
                  rounded up).
                </p>
              )}

              {!isAuthenticated ? (
                <div className="panel-actions">
                  <Link to="/login" className="btn btn-primary">
                    Sign in as customer to reserve
                  </Link>
                </div>
              ) : !isCustomer ? (
                <p className="field-hint">
                  Sign in with a Customer account to place a rental reservation.
                </p>
              ) : !showConfirmStep ? (
                <div className="panel-actions">
                  <button
                    type="button"
                    className="btn btn-primary"
                    onClick={() => {
                      setShowConfirmStep(true)
                      setBookingError(null)
                    }}
                  >
                    Continue to reservation
                  </button>
                </div>
              ) : (
                <div className="reservation-confirm-box">
                  <h3 className="panel-title">Confirm reservation</h3>
                  <dl className="account-details">
                    <div>
                      <dt>Item</dt>
                      <dd>{item.name}</dd>
                    </div>
                    <div>
                      <dt>Provider</dt>
                      <dd>
                        {item.provider.displayName} ({providerTypeLabel(item.provider.providerType)}
                        )
                      </dd>
                    </div>
                    <div>
                      <dt>Dates</dt>
                      <dd>
                        {availability.startDate} &rarr; {availability.endDate} (
                        {availability.rentalDays} days)
                      </dd>
                    </div>
                    <div>
                      <dt>Quantity</dt>
                      <dd>{availability.requestedQuantity}</dd>
                    </div>
                  </dl>

                  {item.provider.rentalTerms && (
                    <p className="field-hint">
                      <strong>Provider rental terms:</strong> {item.provider.rentalTerms}
                    </p>
                  )}

                  <div className="field-group">
                    <label className="field-label" htmlFor="reserve-notes">
                      Notes for provider <span className="field-optional">(optional)</span>
                    </label>
                    <textarea
                      id="reserve-notes"
                      className="field-input field-textarea"
                      rows={2}
                      value={notes}
                      onChange={(e) => setNotes(e.target.value)}
                      placeholder="Pickup time preference or questions..."
                      disabled={submitting}
                    />
                  </div>

                  {bookingError && (
                    <div className="alert alert-error" role="alert">
                      {bookingError}
                    </div>
                  )}

                  <div className="panel-actions">
                    <button
                      type="button"
                      className="btn btn-primary"
                      onClick={handleConfirmReservation}
                      disabled={submitting}
                    >
                      {submitting ? 'Confirming reservation...' : 'Confirm reservation'}
                    </button>
                    <button
                      type="button"
                      className="btn btn-secondary"
                      onClick={() => setShowConfirmStep(false)}
                      disabled={submitting}
                    >
                      Back
                    </button>
                  </div>
                </div>
              )}
            </>
          )}
        </div>
      )}
    </div>
  )
}
