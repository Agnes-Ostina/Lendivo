import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/useAuth'
import {
  convertRelocationToInventory,
  createRelocationOffer,
  getRelocationSubmissionDetail,
  listShopRelocationSubmissions,
  rejectRelocationSubmission,
  requestRelocationMoreInfo,
  shopAcceptRelocationSubmission,
  startRelocationReview,
} from '../services/relocationApi'
import { ApiError } from '../types/auth'
import { formatCurrency, type RentalRateUnit } from '../types/catalogue'
import {
  CONTACT_METHOD_LABELS,
  RELOCATION_CONDITION_LABELS,
  RELOCATION_DECISION_LABELS,
  RELOCATION_STATUS_LABELS,
  relocationStatusPillClass,
  type RelocationSubmissionDetail,
  type RelocationSubmissionStatus,
  type RelocationSubmissionSummary,
} from '../types/relocation'

export function ShopRelocationReviewPage() {
  const navigate = useNavigate()
  const { accessToken, user, logout } = useAuth()
  const isShopOwner = Boolean(user?.roles.includes('SHOP_OWNER'))

  const [submissions, setSubmissions] = useState<RelocationSubmissionSummary[]>([])
  const [selectedDetail, setSelectedDetail] = useState<RelocationSubmissionDetail | null>(null)
  const [statusFilter, setStatusFilter] = useState<RelocationSubmissionStatus | 'ALL'>('ALL')

  const [loading, setLoading] = useState(true)
  const [loadingDetail, setLoadingDetail] = useState(false)
  const [pageError, setPageError] = useState<string | null>(null)
  const [banner, setBanner] = useState<{ kind: 'success' | 'error' | 'info'; message: string } | null>(
    null,
  )

  const [actionBusy, setActionBusy] = useState(false)
  const [infoMessage, setInfoMessage] = useState('')
  const [offerAmount, setOfferAmount] = useState('')
  const [offerNotes, setOfferNotes] = useState('')
  const [offerError, setOfferError] = useState<string | null>(null)
  const [rejectReason, setRejectReason] = useState('')
  const [acceptReason, setAcceptReason] = useState('')

  // Inventory conversion form state (shown ONLY when SHOP_ACCEPTED & SHOP_OWNER)
  const [convRentalRate, setConvRentalRate] = useState('')
  const [convRateUnit, setConvRateUnit] = useState<RentalRateUnit>('DAILY')
  const [convDeposit, setConvDeposit] = useState('')
  const [convQuantity, setConvQuantity] = useState('1')
  const [convNote, setConvNote] = useState('')
  const [convErrors, setConvErrors] = useState<Record<string, string>>({})

  const handleApiError = useCallback(
    (err: unknown, fallback: string, isPage = false) => {
      if (err instanceof ApiError) {
        if (err.status === 401) {
          logout(err.message)
          navigate('/login', { replace: true })
          return
        }
        if (err.fieldErrors && !isPage) {
          setConvErrors(err.fieldErrors)
        }
        if (isPage) setPageError(err.message)
        else setBanner({ kind: 'error', message: err.message })
      } else {
        if (isPage) setPageError(fallback)
        else setBanner({ kind: 'error', message: fallback })
      }
    },
    [logout, navigate],
  )

  const loadQueue = useCallback(async () => {
    if (!accessToken) return
    setLoading(true)
    setPageError(null)
    try {
      const list = await listShopRelocationSubmissions(accessToken, { status: statusFilter })
      setSubmissions(list)
    } catch (err) {
      handleApiError(err, 'Unable to load shop relocation submissions.', true)
    } finally {
      setLoading(false)
    }
  }, [accessToken, statusFilter, handleApiError])

  useEffect(() => {
    void loadQueue()
  }, [loadQueue])

  const loadDetail = async (submissionId: string) => {
    if (!accessToken) return
    setLoadingDetail(true)
    setBanner(null)
    setOfferError(null)
    setConvErrors({})
    try {
      const detail = await getRelocationSubmissionDetail(accessToken, submissionId)
      setSelectedDetail(detail)
    } catch (err) {
      handleApiError(err, 'Unable to load submission detail.')
    } finally {
      setLoadingDetail(false)
    }
  }

  const handleStartReview = async () => {
    if (!accessToken || !selectedDetail || actionBusy) return
    setActionBusy(true)
    setBanner(null)
    try {
      const updated = await startRelocationReview(accessToken, selectedDetail.id)
      setSelectedDetail(updated)
      setBanner({ kind: 'success', message: 'Submission moved to Under Review.' })
      await loadQueue()
    } catch (err) {
      handleApiError(err, 'Unable to start review.')
    } finally {
      setActionBusy(false)
    }
  }

  const handleRequestMoreInfo = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!accessToken || !selectedDetail || actionBusy) return
    if (!infoMessage.trim()) {
      setBanner({ kind: 'error', message: 'Specify what additional information is needed.' })
      return
    }
    setActionBusy(true)
    setBanner(null)
    try {
      const updated = await requestRelocationMoreInfo(
        accessToken,
        selectedDetail.id,
        infoMessage.trim(),
      )
      setSelectedDetail(updated)
      setInfoMessage('')
      setBanner({ kind: 'info', message: 'Requested additional information from seller.' })
      await loadQueue()
    } catch (err) {
      handleApiError(err, 'Unable to request additional information.')
    } finally {
      setActionBusy(false)
    }
  }

  const handleCreateOffer = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!accessToken || !selectedDetail || actionBusy) return
    const parsed = Number(offerAmount)
    if (!Number.isFinite(parsed) || parsed <= 0) {
      setOfferError('Offer amount must be greater than zero.')
      return
    }
    setOfferError(null)
    setActionBusy(true)
    setBanner(null)
    try {
      const updated = await createRelocationOffer(accessToken, selectedDetail.id, {
        offerAmount: parsed,
        offerNotes: offerNotes.trim() || undefined,
      })
      setSelectedDetail(updated)
      setOfferAmount('')
      setOfferNotes('')
      setBanner({
        kind: 'success',
        message: `Offer of ${formatCurrency(parsed)} sent to relocation seller.`,
      })
      await loadQueue()
    } catch (err) {
      handleApiError(err, 'Unable to create offer.')
    } finally {
      setActionBusy(false)
    }
  }

  const handleShopAccept = async () => {
    if (!accessToken || !selectedDetail || actionBusy) return
    setActionBusy(true)
    setBanner(null)
    try {
      const updated = await shopAcceptRelocationSubmission(
        accessToken,
        selectedDetail.id,
        acceptReason.trim() || undefined,
      )
      setSelectedDetail(updated)
      setAcceptReason('')
      setBanner({
        kind: 'success',
        message:
          'Shop acceptance confirmed. You may now explicitly convert this item into draft shop inventory.',
      })
      await loadQueue()
    } catch (err) {
      handleApiError(err, 'Unable to confirm shop acceptance.')
    } finally {
      setActionBusy(false)
    }
  }

  const handleReject = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!accessToken || !selectedDetail || actionBusy) return
    if (!rejectReason.trim()) {
      setBanner({ kind: 'error', message: 'A rejection reason is required.' })
      return
    }
    setActionBusy(true)
    setBanner(null)
    try {
      const updated = await rejectRelocationSubmission(
        accessToken,
        selectedDetail.id,
        rejectReason.trim(),
      )
      setSelectedDetail(updated)
      setRejectReason('')
      setBanner({ kind: 'info', message: 'Submission rejected.' })
      await loadQueue()
    } catch (err) {
      handleApiError(err, 'Unable to reject submission.')
    } finally {
      setActionBusy(false)
    }
  }

  const handleConvertToInventory = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!accessToken || !selectedDetail || actionBusy) return

    const errors: Record<string, string> = {}
    const rate = Number(convRentalRate)
    const deposit = Number(convDeposit)
    const qty = Number(convQuantity)
    if (!Number.isFinite(rate) || rate <= 0) {
      errors.rentalRate = 'Rental rate must be greater than zero.'
    }
    if (!Number.isFinite(deposit) || deposit < 0) {
      errors.refundableDeposit = 'Refundable deposit cannot be negative.'
    }
    if (!Number.isInteger(qty) || qty < 1) {
      errors.totalQuantity = 'Total quantity must be at least 1.'
    }
    if (Object.keys(errors).length > 0) {
      setConvErrors(errors)
      return
    }

    setConvErrors({})
    setActionBusy(true)
    setBanner(null)
    try {
      const result = await convertRelocationToInventory(accessToken, selectedDetail.id, {
        rentalRate: rate,
        rentalRateUnit: convRateUnit,
        refundableDeposit: deposit,
        totalQuantity: qty,
        conversionNote: convNote.trim() || undefined,
      })
      setSelectedDetail(result.submission)
      setConvRentalRate('')
      setConvDeposit('')
      setConvNote('')
      setBanner({
        kind: 'success',
        message: `Created DRAFT shop inventory item "${result.createdRentalItem.name}" (not auto-published).`,
      })
      await loadQueue()
    } catch (err) {
      handleApiError(err, 'Unable to convert submission to inventory.')
    } finally {
      setActionBusy(false)
    }
  }

  return (
    <section className="dashboard-card" aria-labelledby="shop-relocation-heading">
      <div className="dashboard-header">
        <p className="eyebrow">SHOP RELOCATION REVIEWS</p>
        <h1 id="shop-relocation-heading" className="dashboard-title">
          Relocation Sell-to-Shop Review Queue
        </h1>
        <p className="dashboard-summary">
          Review household items submitted to your participating shop, request additional details,
          issue purchase offers, confirm acquisition, and convert accepted items into draft shop
          catalogue inventory.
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
          Loading assigned relocation submissions...
        </p>
      )}

      {!loading && pageError && (
        <div className="alert alert-error" role="alert">
          <p>{pageError}</p>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => void loadQueue()}
          >
            Retry
          </button>
        </div>
      )}

      {!loading && !pageError && (
        <>
          <div className="account-panel">
            <div className="shop-detail-head">
              <h2 className="panel-title">Assigned Submissions</h2>
              <div className="shop-detail-actions">
                <label className="field-label" htmlFor="shop-relocation-status-filter">
                  Status
                </label>
                <select
                  id="shop-relocation-status-filter"
                  className="field-input"
                  value={statusFilter}
                  onChange={(e) =>
                    setStatusFilter(e.target.value as RelocationSubmissionStatus | 'ALL')
                  }
                >
                  <option value="ALL">All statuses</option>
                  {(Object.keys(RELOCATION_STATUS_LABELS) as RelocationSubmissionStatus[]).map(
                    (st) => (
                      <option key={st} value={st}>
                        {RELOCATION_STATUS_LABELS[st]}
                      </option>
                    ),
                  )}
                </select>
              </div>
            </div>

            {submissions.length === 0 ? (
              <p className="empty-state">No relocation submissions are assigned to your shop yet.</p>
            ) : (
              <div className="comparison-table-wrap">
                <table className="comparison-table">
                  <thead>
                    <tr>
                      <th scope="col">Reference</th>
                      <th scope="col">Item</th>
                      <th scope="col">Seller &amp; City</th>
                      <th scope="col">Expected Price</th>
                      <th scope="col">Status</th>
                      <th scope="col">Actions</th>
                    </tr>
                  </thead>
                  <tbody>
                    {submissions.map((sub) => (
                      <tr key={sub.id}>
                        <td>
                          <strong>{sub.submissionReference}</strong>
                        </td>
                        <td>
                          {sub.itemTitle}
                          <div className="field-hint">
                            {sub.categoryName} · {RELOCATION_CONDITION_LABELS[sub.itemCondition]}
                          </div>
                        </td>
                        <td>
                          {sub.sellerName} ({sub.collectionCity})
                        </td>
                        <td>
                          {sub.expectedSellingPrice != null
                            ? formatCurrency(sub.expectedSellingPrice)
                            : 'Not specified'}
                        </td>
                        <td>
                          <span className={relocationStatusPillClass(sub.status)}>
                            {RELOCATION_STATUS_LABELS[sub.status]}
                          </span>
                        </td>
                        <td>
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            onClick={() => void loadDetail(sub.id)}
                          >
                            Review
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>

          {loadingDetail && (
            <p className="loading-state" role="status">
              Loading submission details...
            </p>
          )}

          {selectedDetail && !loadingDetail && (
            <div className="account-panel">
              <div className="shop-detail-head">
                <div className="shop-detail-title-row">
                  <h2 className="panel-title">
                    {selectedDetail.submissionReference} · {selectedDetail.itemTitle}
                  </h2>
                  <span className={relocationStatusPillClass(selectedDetail.status)}>
                    {RELOCATION_STATUS_LABELS[selectedDetail.status]}
                  </span>
                </div>
                {(selectedDetail.status === 'SUBMITTED' ||
                  selectedDetail.status === 'INFORMATION_PROVIDED' ||
                  selectedDetail.status === 'OFFER_DECLINED') && (
                  <button
                    type="button"
                    className="btn btn-primary btn-sm"
                    onClick={() => void handleStartReview()}
                    disabled={actionBusy}
                  >
                    Start review
                  </button>
                )}
              </div>

              <dl className="account-details shop-details-grid">
                <div>
                  <dt>Category &amp; condition</dt>
                  <dd>
                    {selectedDetail.categoryName} ·{' '}
                    {RELOCATION_CONDITION_LABELS[selectedDetail.itemCondition]}
                  </dd>
                </div>
                <div>
                  <dt>Expected selling price</dt>
                  <dd>
                    {selectedDetail.expectedSellingPrice != null
                      ? formatCurrency(selectedDetail.expectedSellingPrice)
                      : 'Open to offer'}
                  </dd>
                </div>
                <div>
                  <dt>Seller contact</dt>
                  <dd>
                    {selectedDetail.contactName} · {selectedDetail.contactPhone} (
                    {CONTACT_METHOD_LABELS[selectedDetail.preferredContactMethod]})
                  </dd>
                </div>
                <div>
                  <dt>Collection location</dt>
                  <dd>
                    {selectedDetail.collectionAddress}, {selectedDetail.collectionCity}
                  </dd>
                </div>
                <div className="detail-span-full">
                  <dt>Description</dt>
                  <dd>{selectedDetail.itemDescription}</dd>
                </div>
                {selectedDetail.existingDefects && (
                  <div className="detail-span-full">
                    <dt>Existing defects</dt>
                    <dd>{selectedDetail.existingDefects}</dd>
                  </div>
                )}
                {selectedDetail.latestSellerResponse && (
                  <div className="detail-span-full">
                    <dt>Latest seller info response</dt>
                    <dd>{selectedDetail.latestSellerResponse}</dd>
                  </div>
                )}
              </dl>

              {selectedDetail.images.length > 0 && (
                <div className="condition-summary-block">
                  <h3 className="panel-title">Item Photographs</h3>
                  <div className="item-thumb-strip">
                    {selectedDetail.images.map((img) => (
                      <a
                        key={img.id}
                        href={img.accessUrl}
                        target="_blank"
                        rel="noreferrer"
                        className="relocation-preview-tile"
                      >
                        <img
                          src={img.accessUrl}
                          alt={img.originalFilename}
                          className="relocation-preview-img"
                        />
                      </a>
                    ))}
                  </div>
                </div>
              )}

              {(selectedDetail.status === 'UNDER_REVIEW' ||
                selectedDetail.status === 'INFORMATION_PROVIDED') && (
                <div className="condition-summary-block">
                  <h3 className="panel-title">Request Additional Information</h3>
                  <form className="auth-form" onSubmit={handleRequestMoreInfo} noValidate>
                    <div className="field-group">
                      <label className="field-label" htmlFor="shop-info-msg">
                        Information needed from seller
                      </label>
                      <input
                        id="shop-info-msg"
                        type="text"
                        className="field-input"
                        value={infoMessage}
                        onChange={(e) => setInfoMessage(e.target.value)}
                        disabled={actionBusy}
                      />
                    </div>
                    <button type="submit" className="btn btn-secondary btn-sm" disabled={actionBusy}>
                      Request more info
                    </button>
                  </form>
                </div>
              )}

              {(selectedDetail.status === 'UNDER_REVIEW' ||
                selectedDetail.status === 'INFORMATION_PROVIDED' ||
                selectedDetail.status === 'OFFER_DECLINED') && (
                <div className="condition-summary-block">
                  <h3 className="panel-title">Make Purchase Offer</h3>
                  <form className="auth-form" onSubmit={handleCreateOffer} noValidate>
                    <div className="form-grid-two">
                      <div className="field-group">
                        <label className="field-label" htmlFor="shop-offer-amount">
                          Offer amount (LKR)
                        </label>
                        <input
                          id="shop-offer-amount"
                          type="number"
                          step="0.01"
                          className="field-input"
                          value={offerAmount}
                          onChange={(e) => setOfferAmount(e.target.value)}
                          disabled={actionBusy}
                        />
                        {offerError && (
                          <p className="field-error" role="alert">
                            {offerError}
                          </p>
                        )}
                      </div>
                      <div className="field-group">
                        <label className="field-label" htmlFor="shop-offer-notes">
                          Offer notes <span className="field-optional">(optional)</span>
                        </label>
                        <input
                          id="shop-offer-notes"
                          type="text"
                          className="field-input"
                          value={offerNotes}
                          onChange={(e) => setOfferNotes(e.target.value)}
                          disabled={actionBusy}
                        />
                      </div>
                    </div>
                    <button type="submit" className="btn btn-primary btn-sm" disabled={actionBusy}>
                      Send offer
                    </button>
                  </form>
                </div>
              )}

              {(selectedDetail.status === 'OFFER_ACCEPTED' ||
                selectedDetail.status === 'UNDER_REVIEW' ||
                selectedDetail.status === 'INFORMATION_PROVIDED') && (
                <div className="condition-summary-block">
                  <h3 className="panel-title">Explicit Shop Acceptance</h3>
                  <p className="field-hint">
                    Confirming shop acceptance approves acquisition of this item. Inventory is NOT
                    created until you complete the separate inventory conversion step.
                  </p>
                  <div className="field-group">
                    <label className="field-label" htmlFor="shop-accept-reason">
                      Acceptance note <span className="field-optional">(optional)</span>
                    </label>
                    <input
                      id="shop-accept-reason"
                      type="text"
                      className="field-input"
                      value={acceptReason}
                      onChange={(e) => setAcceptReason(e.target.value)}
                      disabled={actionBusy}
                    />
                  </div>
                  <button
                    type="button"
                    className="btn btn-primary btn-sm"
                    onClick={() => void handleShopAccept()}
                    disabled={actionBusy}
                  >
                    Confirm shop acceptance
                  </button>
                </div>
              )}

              {selectedDetail.convertibleToInventory && isShopOwner && (
                <div className="condition-summary-block">
                  <h3 className="panel-title">Convert to Draft Shop Catalogue Inventory</h3>
                  <p className="field-hint">
                    Supply rental pricing details to create a <strong>DRAFT</strong> catalogue item
                    linked to this submission. It will NOT be auto-published to the public
                    marketplace.
                  </p>
                  <form className="auth-form" onSubmit={handleConvertToInventory} noValidate>
                    <div className="form-grid-two">
                      <div className="field-group">
                        <label className="field-label" htmlFor="conv-rate">
                          Rental rate (LKR)
                        </label>
                        <input
                          id="conv-rate"
                          type="number"
                          step="0.01"
                          className="field-input"
                          value={convRentalRate}
                          onChange={(e) => setConvRentalRate(e.target.value)}
                          disabled={actionBusy}
                        />
                        {convErrors.rentalRate && (
                          <p className="field-error" role="alert">
                            {convErrors.rentalRate}
                          </p>
                        )}
                      </div>
                      <div className="field-group">
                        <label className="field-label" htmlFor="conv-unit">
                          Rate unit
                        </label>
                        <select
                          id="conv-unit"
                          className="field-input"
                          value={convRateUnit}
                          onChange={(e) => setConvRateUnit(e.target.value as RentalRateUnit)}
                          disabled={actionBusy}
                        >
                          <option value="HOURLY">Hourly</option>
                          <option value="DAILY">Daily</option>
                          <option value="WEEKLY">Weekly</option>
                        </select>
                      </div>
                    </div>
                    <div className="form-grid-two">
                      <div className="field-group">
                        <label className="field-label" htmlFor="conv-deposit">
                          Refundable deposit (LKR)
                        </label>
                        <input
                          id="conv-deposit"
                          type="number"
                          step="0.01"
                          className="field-input"
                          value={convDeposit}
                          onChange={(e) => setConvDeposit(e.target.value)}
                          disabled={actionBusy}
                        />
                        {convErrors.refundableDeposit && (
                          <p className="field-error" role="alert">
                            {convErrors.refundableDeposit}
                          </p>
                        )}
                      </div>
                      <div className="field-group">
                        <label className="field-label" htmlFor="conv-qty">
                          Total quantity
                        </label>
                        <input
                          id="conv-qty"
                          type="number"
                          min={1}
                          className="field-input"
                          value={convQuantity}
                          onChange={(e) => setConvQuantity(e.target.value)}
                          disabled={actionBusy}
                        />
                        {convErrors.totalQuantity && (
                          <p className="field-error" role="alert">
                            {convErrors.totalQuantity}
                          </p>
                        )}
                      </div>
                    </div>
                    <div className="field-group">
                      <label className="field-label" htmlFor="conv-note">
                        Conversion note <span className="field-optional">(optional)</span>
                      </label>
                      <input
                        id="conv-note"
                        type="text"
                        className="field-input"
                        value={convNote}
                        onChange={(e) => setConvNote(e.target.value)}
                        disabled={actionBusy}
                      />
                    </div>
                    <button type="submit" className="btn btn-primary btn-sm" disabled={actionBusy}>
                      {actionBusy ? 'Converting...' : 'Convert to draft shop inventory'}
                    </button>
                  </form>
                </div>
              )}

              {selectedDetail.convertedRentalItemId && (
                <div className="alert alert-success" role="status">
                  Converted to draft inventory item{' '}
                  <strong>{selectedDetail.convertedRentalItemName}</strong>.{' '}
                  <Link to="/inventory">Manage in Inventory</Link>
                </div>
              )}

              {!['SHOP_ACCEPTED', 'REJECTED', 'WITHDRAWN', 'COMPLETED'].includes(
                selectedDetail.status,
              ) && (
                <div className="condition-summary-block">
                  <h3 className="panel-title">Reject Submission</h3>
                  <form className="auth-form" onSubmit={handleReject} noValidate>
                    <div className="field-group">
                      <label className="field-label" htmlFor="shop-reject-reason">
                        Rejection reason
                      </label>
                      <input
                        id="shop-reject-reason"
                        type="text"
                        className="field-input"
                        value={rejectReason}
                        onChange={(e) => setRejectReason(e.target.value)}
                        disabled={actionBusy}
                      />
                    </div>
                    <button
                      type="submit"
                      className="btn btn-danger-outline btn-sm"
                      disabled={actionBusy}
                    >
                      Reject submission
                    </button>
                  </form>
                </div>
              )}

              {selectedDetail.decisions.length > 0 && (
                <div className="condition-summary-block">
                  <h3 className="panel-title">Previous Decisions &amp; Offers</h3>
                  <ul className="status-timeline">
                    {selectedDetail.decisions.map((d) => (
                      <li key={d.id} className="status-timeline-item">
                        <strong>{RELOCATION_DECISION_LABELS[d.decisionType]}</strong> ·{' '}
                        {d.decidedByName} · {new Date(d.decidedAt).toLocaleString()}
                        {d.offerAmount != null && ` · ${formatCurrency(d.offerAmount)}`}
                        {d.reason && <p className="status-timeline-note">{d.reason}</p>}
                      </li>
                    ))}
                  </ul>
                </div>
              )}

              <div className="condition-summary-block">
                <h3 className="panel-title">Status History</h3>
                <ol className="status-timeline">
                  {selectedDetail.statusHistory.map((h) => (
                    <li key={h.id} className="status-timeline-item">
                      <strong>
                        {h.previousStatus
                          ? `${RELOCATION_STATUS_LABELS[h.previousStatus]} → ${RELOCATION_STATUS_LABELS[h.newStatus]}`
                          : RELOCATION_STATUS_LABELS[h.newStatus]}
                      </strong>{' '}
                      <span className="field-hint">
                        {new Date(h.changedAt).toLocaleString()} · {h.changedByName}
                      </span>
                      {h.note && <p className="status-timeline-note">{h.note}</p>}
                    </li>
                  ))}
                </ol>
              </div>
            </div>
          )}
        </>
      )}
    </section>
  )
}
