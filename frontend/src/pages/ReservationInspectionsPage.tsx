import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { InspectionPanel } from '../components/InspectionPanel'
import { useAuth } from '../context/useAuth'
import { inspectionApi } from '../services/inspectionApi'
import { reservationApi } from '../services/reservationApi'
import { ApiError } from '../types/auth'
import type {
  ConditionInspection,
  InspectionType,
  UpdateInspectionInput,
} from '../types/inspection'
import {
  RESERVATION_STATUS_LABELS,
  reservationStatusPillClass,
  type ReservationDetail,
} from '../types/reservation'

export function ReservationInspectionsPage() {
  const { reservationId } = useParams<{ reservationId: string }>()
  const { accessToken, user, logout } = useAuth()
  const navigate = useNavigate()

  const isCustomer = user?.roles.includes('CUSTOMER') ?? false
  const isProvider =
    (user?.roles.includes('SHOP_OWNER') ?? false) ||
    (user?.roles.includes('INDIVIDUAL_LENDER') ?? false)
  const isAdmin = user?.roles.includes('ADMIN') ?? false

  const [reservation, setReservation] = useState<ReservationDetail | null>(null)
  const [inspections, setInspections] = useState<ConditionInspection[]>([])
  const [selectedRentalItemId, setSelectedRentalItemId] = useState<string>('')
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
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
      const [resDetail, resInspections] = await Promise.all([
        reservationApi.getReservationDetail(accessToken, reservationId),
        inspectionApi.listInspections(accessToken, reservationId),
      ])
      setReservation(resDetail)
      setInspections(resInspections)
      setSelectedRentalItemId((current) => {
        if (current && resDetail.items.some((item) => item.rentalItemId === current)) {
          return current
        }
        return resDetail.items[0]?.rentalItemId ?? ''
      })
    } catch (err) {
      handleApiError(err, 'Unable to load reservation inspections.', true)
    } finally {
      setLoading(false)
    }
  }, [accessToken, handleApiError, reservationId])

  useEffect(() => {
    void loadData()
  }, [loadData])

  const upsertInspection = (updated: ConditionInspection) => {
    setInspections((prev) => {
      const exists = prev.some((i) => i.id === updated.id)
      return exists ? prev.map((i) => (i.id === updated.id ? updated : i)) : [...prev, updated]
    })
  }

  const handleCreate = async (type: InspectionType) => {
    if (!accessToken || !reservationId || !selectedRentalItemId) return
    setBusy(true)
    setFeedback(null)
    try {
      const created = await inspectionApi.createInspection(accessToken, reservationId, type, {
        rentalItemId: selectedRentalItemId,
      })
      upsertInspection(created)
      setFeedback({
        kind: 'success',
        message: `${type === 'PICKUP' ? 'Pickup' : 'Return'} inspection started.`,
      })
    } catch (err) {
      handleApiError(err, 'Unable to start inspection.')
    } finally {
      setBusy(false)
    }
  }

  const handleUpdate = async (inspectionId: string, input: UpdateInspectionInput) => {
    if (!accessToken || !reservationId) return
    setBusy(true)
    setFeedback(null)
    try {
      const updated = await inspectionApi.updateInspection(
        accessToken,
        reservationId,
        inspectionId,
        input,
      )
      upsertInspection(updated)
      setFeedback({ kind: 'success', message: 'Inspection condition notes saved.' })
    } catch (err) {
      handleApiError(err, 'Unable to save inspection notes.')
    } finally {
      setBusy(false)
    }
  }

  const handleUploadEvidence = async (
    inspectionId: string,
    files: File[],
    caption?: string,
  ) => {
    if (!accessToken || !reservationId) return
    setBusy(true)
    setFeedback(null)
    try {
      const added = await inspectionApi.uploadEvidence(
        accessToken,
        reservationId,
        inspectionId,
        files,
        caption,
      )
      setInspections((prev) =>
        prev.map((insp) =>
          insp.id === inspectionId
            ? {
                ...insp,
                status: insp.status === 'NOT_STARTED' ? 'IN_PROGRESS' : insp.status,
                evidence: [...insp.evidence, ...added],
              }
            : insp,
        ),
      )
      setFeedback({
        kind: 'success',
        message: `Uploaded ${added.length} evidence photo${added.length === 1 ? '' : 's'}.`,
      })
    } catch (err) {
      handleApiError(err, 'Unable to upload photo evidence.')
    } finally {
      setBusy(false)
    }
  }

  const handleComplete = async (inspectionId: string) => {
    if (!accessToken || !reservationId) return
    setBusy(true)
    setFeedback(null)
    try {
      const completed = await inspectionApi.completeInspection(
        accessToken,
        reservationId,
        inspectionId,
      )
      upsertInspection(completed)
      setFeedback({
        kind: 'success',
        message: `${completed.inspectionType === 'PICKUP' ? 'Pickup' : 'Return'} inspection marked as Completed. Both parties can now acknowledge it.`,
      })
    } catch (err) {
      handleApiError(err, 'Unable to complete inspection.')
    } finally {
      setBusy(false)
    }
  }

  const handleAcknowledgeCustomer = async (inspectionId: string, note?: string) => {
    if (!accessToken || !reservationId) return
    setBusy(true)
    setFeedback(null)
    try {
      const updated = await inspectionApi.acknowledgeAsCustomer(
        accessToken,
        reservationId,
        inspectionId,
        note,
      )
      upsertInspection(updated)
      setFeedback({ kind: 'success', message: 'Customer acknowledgement recorded.' })
    } catch (err) {
      handleApiError(err, 'Unable to record customer acknowledgement.')
    } finally {
      setBusy(false)
    }
  }

  const handleAcknowledgeProvider = async (inspectionId: string, note?: string) => {
    if (!accessToken || !reservationId) return
    setBusy(true)
    setFeedback(null)
    try {
      const updated = await inspectionApi.acknowledgeAsProvider(
        accessToken,
        reservationId,
        inspectionId,
        note,
      )
      upsertInspection(updated)
      setFeedback({ kind: 'success', message: 'Provider acknowledgement recorded.' })
    } catch (err) {
      handleApiError(err, 'Unable to record provider acknowledgement.')
    } finally {
      setBusy(false)
    }
  }

  const backRoute = isCustomer && !isProvider ? '/reservations' : '/provider/reservations'

  if (loading) {
    return (
      <section className="dashboard-card shop-management-card">
        <p className="field-hint" role="status">
          Loading condition inspections...
        </p>
      </section>
    )
  }

  if (error || !reservation) {
    return (
      <section className="dashboard-card shop-management-card">
        <div className="alert alert-error" role="alert">
          {error ?? 'Unable to load reservation inspections.'}
        </div>
        <div className="panel-actions">
          <Link to={backRoute} className="btn btn-secondary">
            Back to reservations
          </Link>
        </div>
      </section>
    )
  }

  const pickupInspection =
    inspections.find(
      (i) => i.rentalItemId === selectedRentalItemId && i.inspectionType === 'PICKUP',
    ) ?? null
  const returnInspection =
    inspections.find(
      (i) => i.rentalItemId === selectedRentalItemId && i.inspectionType === 'RETURN',
    ) ?? null

  const baselineSnapshot =
    pickupInspection?.baselineCondition ?? returnInspection?.baselineCondition ?? null

  const isCancelled = reservation.status === 'CANCELLED'
  const canStartReturn =
    !isCancelled &&
    reservation.status !== 'RESERVED' &&
    reservation.status !== 'ADVANCE_PAID'

  const canManage = isProvider || isAdmin

  return (
    <section
      className="dashboard-card shop-management-card"
      aria-labelledby="inspections-heading"
    >
      <div className="detail-breadcrumb">
        <Link to={backRoute} className="btn btn-secondary btn-sm">
          &larr; Back to reservations
        </Link>
      </div>

      <div className="profile-header-row">
        <div>
          <p className="eyebrow">HANDOVER &amp; RETURN EVIDENCE</p>
          <div className="shop-detail-title-row">
            <h1 id="inspections-heading" className="dashboard-title">
              Condition Inspections · {reservation.reservationReference}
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
      </div>

      {reservation.items.length > 1 && (
        <div className="reservation-filter-bar">
          <div className="field-group">
            <label className="field-label" htmlFor="inspection-item-select">
              Select reserved item
            </label>
            <select
              id="inspection-item-select"
              className="field-input"
              value={selectedRentalItemId}
              onChange={(e) => setSelectedRentalItemId(e.target.value)}
            >
              {reservation.items.map((line) => (
                <option key={line.rentalItemId} value={line.rentalItemId}>
                  {line.itemName} (Qty {line.quantity})
                </option>
              ))}
            </select>
          </div>
        </div>
      )}

      {feedback && (
        <div
          className={`alert alert-${feedback.kind}`}
          role={feedback.kind === 'error' ? 'alert' : 'status'}
        >
          {feedback.message}
        </div>
      )}

      {baselineSnapshot && (
        <div className="account-panel baseline-reference-panel">
          <h2 className="panel-title">Original catalogue condition (read-only baseline)</h2>
          <p className="field-hint">
            Pre-existing listing condition preserved from the catalogue for side-by-side comparison.
          </p>
          <dl className="account-details shop-details-grid">
            <div>
              <dt>Pre-existing damage</dt>
              <dd>{baselineSnapshot.preExistingDamage || 'None noted'}</dd>
            </div>
            <div>
              <dt>Wear and tear</dt>
              <dd>{baselineSnapshot.wearAndTear || 'None noted'}</dd>
            </div>
            <div>
              <dt>Missing accessories</dt>
              <dd>{baselineSnapshot.missingAccessories || 'None noted'}</dd>
            </div>
            <div>
              <dt>Special notes</dt>
              <dd>{baselineSnapshot.specialNotes || 'None noted'}</dd>
            </div>
          </dl>

          {baselineSnapshot.photos.length > 0 && (
            <div className="item-image-grid">
              {baselineSnapshot.photos.map((photo) => (
                <div key={photo.id} className="item-image-card">
                  <div className="item-image-thumb-wrap">
                    <img
                      src={photo.accessUrl}
                      alt={photo.originalFilename}
                      className="item-image-thumb"
                      loading="lazy"
                    />
                  </div>
                  <span className="item-image-name">{photo.originalFilename}</span>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      <div className="inspections-comparison-grid">
        <InspectionPanel
          key={`pickup-${pickupInspection?.id ?? 'new'}-${pickupInspection?.updatedAt ?? ''}`}
          type="PICKUP"
          inspection={pickupInspection}
          canCreate={canManage && !isCancelled}
          canManage={canManage}
          canUploadEvidence={isProvider || isCustomer || isAdmin}
          canAcknowledgeAsCustomer={isCustomer}
          canAcknowledgeAsProvider={isProvider}
          disabledReason={
            isCancelled ? 'Inspections are disabled for cancelled reservations.' : null
          }
          busy={busy}
          onCreate={() => handleCreate('PICKUP')}
          onUpdate={handleUpdate}
          onUploadEvidence={handleUploadEvidence}
          onComplete={handleComplete}
          onAcknowledgeCustomer={handleAcknowledgeCustomer}
          onAcknowledgeProvider={handleAcknowledgeProvider}
        />

        <InspectionPanel
          key={`return-${returnInspection?.id ?? 'new'}-${returnInspection?.updatedAt ?? ''}`}
          type="RETURN"
          inspection={returnInspection}
          canCreate={canManage && canStartReturn}
          canManage={canManage}
          canUploadEvidence={isProvider || isCustomer || isAdmin}
          canAcknowledgeAsCustomer={isCustomer}
          canAcknowledgeAsProvider={isProvider}
          disabledReason={
            isCancelled
              ? 'Inspections are disabled for cancelled reservations.'
              : !canStartReturn
                ? 'Return inspection becomes available once the reservation is marked as Rented.'
                : null
          }
          busy={busy}
          onCreate={() => handleCreate('RETURN')}
          onUpdate={handleUpdate}
          onUploadEvidence={handleUploadEvidence}
          onComplete={handleComplete}
          onAcknowledgeCustomer={handleAcknowledgeCustomer}
          onAcknowledgeProvider={handleAcknowledgeProvider}
        />
      </div>
    </section>
  )
}
