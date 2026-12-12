import { useCallback, useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ReservationDetailPanel } from '../components/ReservationDetailPanel'
import { useAuth } from '../context/useAuth'
import { reservationApi } from '../services/reservationApi'
import { ApiError } from '../types/auth'
import { formatCurrency } from '../types/catalogue'
import {
  RESERVATION_STATUS_FILTER_OPTIONS,
  RESERVATION_STATUS_LABELS,
  reservationStatusPillClass,
  type ReservationDetail,
  type ReservationPageResponse,
  type ReservationStatus,
  type ReservationSummary,
} from '../types/reservation'

const PAGE_SIZE = 10

export function ProviderReservationsPage() {
  const { accessToken, user, logout } = useAuth()
  const navigate = useNavigate()

  const isAdminOnly =
    (user?.roles.includes('ADMIN') ?? false) &&
    !(user?.roles.includes('SHOP_OWNER') ?? false) &&
    !(user?.roles.includes('INDIVIDUAL_LENDER') ?? false)

  const [statusFilter, setStatusFilter] = useState<'ALL' | ReservationStatus>('ALL')
  const [page, setPage] = useState(0)
  const [listData, setListData] = useState<ReservationPageResponse<ReservationSummary> | null>(null)
  const [selectedId, setSelectedId] = useState<string | null>(null)
  const [selectedDetail, setSelectedDetail] = useState<ReservationDetail | null>(null)

  const [loadingList, setLoadingList] = useState(true)
  const [loadingDetail, setLoadingDetail] = useState(false)
  const [busy, setBusy] = useState(false)
  const [feedback, setFeedback] = useState<{
    kind: 'success' | 'error' | 'info'
    message: string
  } | null>(null)

  const handleApiError = useCallback(
    (err: unknown, fallback: string) => {
      if (err instanceof ApiError) {
        if (err.status === 401) {
          logout('Your session has expired. Please sign in again.')
          navigate('/login', { replace: true })
          return
        }
        setFeedback({ kind: 'error', message: err.message })
        return
      }
      setFeedback({ kind: 'error', message: fallback })
    },
    [logout, navigate],
  )

  const loadList = useCallback(async () => {
    if (!accessToken) return
    setLoadingList(true)
    try {
      const data = await reservationApi.listProviderReservations(accessToken, {
        status: statusFilter,
        page,
        size: PAGE_SIZE,
      })
      setListData(data)
      setSelectedId((current) => {
        if (current && data.items.some((item) => item.id === current)) {
          return current
        }
        return data.items[0]?.id ?? null
      })
    } catch (err) {
      handleApiError(err, 'Unable to load provider reservations.')
    } finally {
      setLoadingList(false)
    }
  }, [accessToken, handleApiError, page, statusFilter])

  useEffect(() => {
    void loadList()
  }, [loadList])

  useEffect(() => {
    if (!accessToken || !selectedId) {
      setSelectedDetail(null)
      return
    }
    let active = true
    setLoadingDetail(true)
    reservationApi
      .getReservationDetail(accessToken, selectedId)
      .then((detail) => {
        if (active) setSelectedDetail(detail)
      })
      .catch((err) => {
        if (active) handleApiError(err, 'Unable to load reservation details.')
      })
      .finally(() => {
        if (active) setLoadingDetail(false)
      })
    return () => {
      active = false
    }
  }, [accessToken, handleApiError, selectedId])

  const handleTransition = async (targetStatus: ReservationStatus, note?: string) => {
    if (!accessToken || !selectedDetail) return
    setBusy(true)
    setFeedback(null)
    try {
      const updated = await reservationApi.transitionStatus(
        accessToken,
        selectedDetail.id,
        targetStatus,
        note,
      )
      setSelectedDetail(updated)
      setFeedback({
        kind: 'success',
        message: `Reservation ${updated.reservationReference} updated to ${RESERVATION_STATUS_LABELS[updated.status]}.`,
      })
      await loadList()
    } catch (err) {
      handleApiError(err, 'Unable to update reservation status.')
    } finally {
      setBusy(false)
    }
  }

  const handleCancel = async (reason?: string) => {
    if (!accessToken || !selectedDetail) return
    setBusy(true)
    setFeedback(null)
    try {
      const updated = await reservationApi.cancelReservation(
        accessToken,
        selectedDetail.id,
        reason,
      )
      setSelectedDetail(updated)
      setFeedback({
        kind: 'info',
        message: `Reservation ${updated.reservationReference} has been cancelled.`,
      })
      await loadList()
    } catch (err) {
      handleApiError(err, 'Unable to cancel this reservation.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <section
      className="dashboard-card shop-management-card"
      aria-labelledby="provider-reservations-heading"
    >
      <div className="profile-header-row">
        <div>
          <p className="eyebrow">
            {isAdminOnly ? 'ADMIN RESERVATION OVERSIGHT' : 'PROVIDER FULFILMENT'}
          </p>
          <h1 id="provider-reservations-heading" className="dashboard-title">
            Rental Reservations
          </h1>
          <p className="dashboard-summary">
            Manage incoming bookings for your listings, confirm advance payments, and advance
            reservations through handover, return, quality test, and final settlement.
          </p>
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

      <div className="reservation-filter-bar">
        <div className="field-group">
          <label className="field-label" htmlFor="provider-status-filter">
            Filter by status
          </label>
          <select
            id="provider-status-filter"
            className="field-input"
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value as 'ALL' | ReservationStatus)
              setPage(0)
            }}
          >
            {RESERVATION_STATUS_FILTER_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>
        </div>
        {listData && (
          <p className="field-hint">
            {listData.totalElements} reservation{listData.totalElements === 1 ? '' : 's'}
          </p>
        )}
      </div>

      {loadingList ? (
        <p className="field-hint" role="status">
          Loading reservations...
        </p>
      ) : !listData || listData.items.length === 0 ? (
        <div className="empty-state-panel">
          <h2>No reservations yet</h2>
          <p>
            {statusFilter === 'ALL'
              ? 'No customer reservations have been placed for your listings yet.'
              : 'No reservations match the selected status filter.'}
          </p>
        </div>
      ) : (
        <>
          <div className="shop-workspace">
            <aside className="shop-list" aria-label="Incoming reservations">
              {listData.items.map((res) => (
                <button
                  key={res.id}
                  type="button"
                  className={`shop-list-item${res.id === selectedId ? ' selected' : ''}`}
                  onClick={() => {
                    setSelectedId(res.id)
                    setFeedback(null)
                  }}
                >
                  <div className="shop-list-item-head">
                    <span className="shop-list-item-name">{res.reservationReference}</span>
                    <span className={reservationStatusPillClass(res.status)}>
                      {RESERVATION_STATUS_LABELS[res.status]}
                    </span>
                  </div>
                  <span className="shop-list-item-meta">Customer: {res.customerName}</span>
                  <span className="shop-list-item-meta">
                    {res.startDate} &rarr; {res.endDate} · {formatCurrency(res.grandTotalAmount)}
                  </span>
                </button>
              ))}
            </aside>

            <div className="shop-detail-pane">
              {loadingDetail ? (
                <p className="field-hint">Loading reservation details...</p>
              ) : (
                selectedDetail && (
                  <ReservationDetailPanel
                    mode="provider"
                    detail={selectedDetail}
                    busy={busy}
                    onCancelReservation={handleCancel}
                    onTransitionStatus={handleTransition}
                  />
                )
              )}
            </div>
          </div>

          {listData.totalPages > 1 && (
            <nav className="pagination-bar" aria-label="Provider reservations pagination">
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                disabled={!listData.hasPrevious}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
              >
                Previous
              </button>
              <span className="pagination-status">
                Page {listData.page + 1} of {listData.totalPages}
              </span>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                disabled={!listData.hasNext}
                onClick={() => setPage((p) => p + 1)}
              >
                Next
              </button>
            </nav>
          )}
        </>
      )}
    </section>
  )
}
