import { useCallback, useEffect, useState, type ChangeEvent, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../context/useAuth'
import { catalogueApi } from '../services/catalogueApi'
import {
  acceptRelocationOffer,
  createRelocationSubmission,
  declineRelocationOffer,
  getRelocationSubmissionDetail,
  listMyRelocationSubmissions,
  listParticipatingShops,
  provideRelocationMoreInfo,
  uploadRelocationSubmissionImages,
  withdrawRelocationSubmission,
} from '../services/relocationApi'
import { ApiError } from '../types/auth'
import { formatCurrency, type ItemCategory } from '../types/catalogue'
import {
  CONTACT_METHOD_LABELS,
  RELOCATION_CONDITION_LABELS,
  RELOCATION_DECISION_LABELS,
  RELOCATION_STATUS_LABELS,
  relocationStatusPillClass,
  type ParticipatingShop,
  type PreferredContactMethod,
  type RelocationItemCondition,
  type RelocationSubmissionDetail,
  type RelocationSubmissionStatus,
  type RelocationSubmissionSummary,
} from '../types/relocation'

interface SelectedPreviewFile {
  file: File
  previewUrl: string
}

export function RelocationSellerPage() {
  const navigate = useNavigate()
  const { accessToken, user, logout } = useAuth()

  const [shops, setShops] = useState<ParticipatingShop[]>([])
  const [categories, setCategories] = useState<ItemCategory[]>([])
  const [submissions, setSubmissions] = useState<RelocationSubmissionSummary[]>([])
  const [selectedDetail, setSelectedDetail] = useState<RelocationSubmissionDetail | null>(null)
  const [statusFilter, setStatusFilter] = useState<RelocationSubmissionStatus | 'ALL'>('ALL')

  const [loading, setLoading] = useState(true)
  const [loadingDetail, setLoadingDetail] = useState(false)
  const [pageError, setPageError] = useState<string | null>(null)
  const [banner, setBanner] = useState<{ kind: 'success' | 'error' | 'info'; message: string } | null>(
    null,
  )

  // Submission form state
  const [assignedShopId, setAssignedShopId] = useState('')
  const [categoryId, setCategoryId] = useState('')
  const [itemTitle, setItemTitle] = useState('')
  const [itemDescription, setItemDescription] = useState('')
  const [brandOrModel, setBrandOrModel] = useState('')
  const [itemCondition, setItemCondition] = useState<RelocationItemCondition>('GOOD')
  const [existingDefects, setExistingDefects] = useState('')
  const [conditionNotes, setConditionNotes] = useState('')
  const [expectedPrice, setExpectedPrice] = useState('')
  const [contactName, setContactName] = useState(user?.fullName ?? '')
  const [contactPhone, setContactPhone] = useState(user?.phoneNumber ?? '')
  const [preferredContactMethod, setPreferredContactMethod] =
    useState<PreferredContactMethod>('PHONE')
  const [collectionAddress, setCollectionAddress] = useState('')
  const [collectionCity, setCollectionCity] = useState('')
  const [collectionInstructions, setCollectionInstructions] = useState('')
  const [additionalNotes, setAdditionalNotes] = useState('')
  const [selectedFiles, setSelectedFiles] = useState<SelectedPreviewFile[]>([])
  const [formErrors, setFormErrors] = useState<Record<string, string>>({})
  const [submitting, setSubmitting] = useState(false)

  // Seller detail actions state
  const [infoResponseText, setInfoResponseText] = useState('')
  const [offerNote, setOfferNote] = useState('')
  const [actionBusy, setActionBusy] = useState(false)

  const handleApiError = useCallback(
    (err: unknown, fallback: string, isPage = false) => {
      if (err instanceof ApiError) {
        if (err.status === 401) {
          logout(err.message)
          navigate('/login', { replace: true })
          return
        }
        if (err.fieldErrors && !isPage) {
          setFormErrors(err.fieldErrors)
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

  const loadWorkspace = useCallback(async () => {
    if (!accessToken) return
    setLoading(true)
    setPageError(null)
    try {
      const [loadedShops, loadedCategories, loadedSubs] = await Promise.all([
        listParticipatingShops(accessToken),
        catalogueApi.listCategories(accessToken),
        listMyRelocationSubmissions(accessToken, statusFilter),
      ])
      setShops(loadedShops)
      setCategories(loadedCategories)
      setSubmissions(loadedSubs)
      if (loadedShops.length > 0) {
        setAssignedShopId((prev) => prev || loadedShops[0].shopId)
      }
      if (loadedCategories.length > 0) {
        setCategoryId((prev) => prev || String(loadedCategories[0].id))
      }
    } catch (err) {
      handleApiError(err, 'Unable to load relocation sell-to-shop workspace.', true)
    } finally {
      setLoading(false)
    }
  }, [accessToken, statusFilter, handleApiError])

  useEffect(() => {
    void loadWorkspace()
  }, [loadWorkspace])

  useEffect(() => {
    return () => {
      for (const item of selectedFiles) {
        URL.revokeObjectURL(item.previewUrl)
      }
    }
  }, [selectedFiles])

  const loadDetail = async (submissionId: string) => {
    if (!accessToken) return
    setLoadingDetail(true)
    setBanner(null)
    try {
      const detail = await getRelocationSubmissionDetail(accessToken, submissionId)
      setSelectedDetail(detail)
    } catch (err) {
      handleApiError(err, 'Unable to load submission details.')
    } finally {
      setLoadingDetail(false)
    }
  }

  const handleFileChange = (event: ChangeEvent<HTMLInputElement>) => {
    const fileList = event.target.files
    if (!fileList) return
    const next: SelectedPreviewFile[] = []
    for (const file of Array.from(fileList)) {
      const previewUrl =
        typeof URL.createObjectURL === 'function' ? URL.createObjectURL(file) : file.name
      next.push({ file, previewUrl })
    }
    setSelectedFiles((prev) => [...prev, ...next].slice(0, 8))
  }

  const removeSelectedFile = (index: number) => {
    setSelectedFiles((prev) => prev.filter((_, idx) => idx !== index))
  }

  const handleCreateSubmission = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!accessToken || submitting) return

    const errors: Record<string, string> = {}
    if (!assignedShopId) errors.assignedShopId = 'Select a participating shop.'
    if (!categoryId) errors.categoryId = 'Select an item category.'
    if (!itemTitle.trim()) errors.itemTitle = 'Item title is required.'
    if (!itemDescription.trim()) errors.itemDescription = 'Item description is required.'
    if (!contactName.trim()) errors.contactName = 'Contact name is required.'
    if (!contactPhone.trim()) errors.contactPhone = 'Contact phone number is required.'
    if (!collectionAddress.trim()) errors.collectionAddress = 'Collection address is required.'
    if (!collectionCity.trim()) errors.collectionCity = 'Collection city is required.'
    if (expectedPrice.trim()) {
      const parsed = Number(expectedPrice)
      if (!Number.isFinite(parsed) || parsed <= 0) {
        errors.expectedSellingPrice = 'Expected selling price must be greater than zero.'
      }
    }

    if (Object.keys(errors).length > 0) {
      setFormErrors(errors)
      return
    }

    setSubmitting(true)
    setFormErrors({})
    setBanner(null)

    try {
      const created = await createRelocationSubmission(accessToken, {
        assignedShopId,
        categoryId: Number(categoryId),
        itemTitle: itemTitle.trim(),
        itemDescription: itemDescription.trim(),
        brandOrModel: brandOrModel.trim() || undefined,
        itemCondition,
        existingDefects: existingDefects.trim() || undefined,
        conditionNotes: conditionNotes.trim() || undefined,
        expectedSellingPrice: expectedPrice.trim() ? Number(expectedPrice) : undefined,
        contactName: contactName.trim(),
        contactPhone: contactPhone.trim(),
        preferredContactMethod,
        collectionAddress: collectionAddress.trim(),
        collectionCity: collectionCity.trim(),
        collectionInstructions: collectionInstructions.trim() || undefined,
        additionalNotes: additionalNotes.trim() || undefined,
      })

      let finalDetail = created
      if (selectedFiles.length > 0) {
        const uploaded = await uploadRelocationSubmissionImages(
          accessToken,
          created.id,
          selectedFiles.map((f) => f.file),
        )
        finalDetail = { ...created, images: uploaded }
      }

      setSelectedDetail(finalDetail)
      setItemTitle('')
      setItemDescription('')
      setBrandOrModel('')
      setExistingDefects('')
      setConditionNotes('')
      setExpectedPrice('')
      setCollectionAddress('')
      setCollectionCity('')
      setCollectionInstructions('')
      setAdditionalNotes('')
      setSelectedFiles([])
      setBanner({
        kind: 'success',
        message: `Submission ${created.submissionReference} created and sent to ${created.assignedShopName}.`,
      })
      await loadWorkspace()
    } catch (err) {
      handleApiError(err, 'Unable to submit relocation item.')
    } finally {
      setSubmitting(false)
    }
  }

  const handleProvideMoreInfo = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!accessToken || !selectedDetail || actionBusy) return
    if (!infoResponseText.trim()) {
      setBanner({ kind: 'error', message: 'Please enter a response to the shop’s request.' })
      return
    }
    setActionBusy(true)
    setBanner(null)
    try {
      const updated = await provideRelocationMoreInfo(
        accessToken,
        selectedDetail.id,
        infoResponseText.trim(),
      )
      setSelectedDetail(updated)
      setInfoResponseText('')
      setBanner({ kind: 'success', message: 'Additional information sent to the shop.' })
      await loadWorkspace()
    } catch (err) {
      handleApiError(err, 'Unable to submit additional information.')
    } finally {
      setActionBusy(false)
    }
  }

  const handleOfferDecision = async (offerId: string, decision: 'accept' | 'decline') => {
    if (!accessToken || !selectedDetail || actionBusy) return
    setActionBusy(true)
    setBanner(null)
    try {
      const updated =
        decision === 'accept'
          ? await acceptRelocationOffer(accessToken, selectedDetail.id, offerId, offerNote.trim())
          : await declineRelocationOffer(accessToken, selectedDetail.id, offerId, offerNote.trim())
      setSelectedDetail(updated)
      setOfferNote('')
      setBanner({
        kind: 'success',
        message:
          decision === 'accept'
            ? 'Offer accepted. Awaiting final shop acquisition confirmation.'
            : 'Offer declined. The shop may submit a revised offer or close review.',
      })
      await loadWorkspace()
    } catch (err) {
      handleApiError(err, `Unable to ${decision} offer.`)
    } finally {
      setActionBusy(false)
    }
  }

  const handleWithdraw = async () => {
    if (!accessToken || !selectedDetail || actionBusy) return
    setActionBusy(true)
    setBanner(null)
    try {
      const updated = await withdrawRelocationSubmission(
        accessToken,
        selectedDetail.id,
        'Withdrawn by relocation seller.',
      )
      setSelectedDetail(updated)
      setBanner({ kind: 'info', message: 'Relocation submission withdrawn.' })
      await loadWorkspace()
    } catch (err) {
      handleApiError(err, 'Unable to withdraw submission.')
    } finally {
      setActionBusy(false)
    }
  }

  return (
    <section className="dashboard-card" aria-labelledby="relocation-seller-heading">
      <div className="dashboard-header">
        <p className="eyebrow">RELOCATION SELL-TO-SHOP</p>
        <h1 id="relocation-seller-heading" className="dashboard-title">
          Sell Household Items to Participating Shops
        </h1>
        <p className="dashboard-summary">
          Submit household items you are leaving behind to an approved Lendivo rental shop, share
          photos and condition notes, review offers, and track acquisition status.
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
          Loading relocation sell-to-shop workspace...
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
          <div className="account-panel">
            <h2 className="panel-title">Create New Relocation Submission</h2>
            {shops.length === 0 ? (
              <p className="empty-state">
                No approved participating shops are currently available to accept relocation
                submissions.
              </p>
            ) : (
              <form className="auth-form" onSubmit={handleCreateSubmission} noValidate>
                <div className="form-grid-two">
                  <div className="field-group">
                    <label className="field-label" htmlFor="rel-shop">
                      Participating shop
                    </label>
                    <select
                      id="rel-shop"
                      className="field-input"
                      value={assignedShopId}
                      onChange={(e) => setAssignedShopId(e.target.value)}
                      disabled={submitting}
                    >
                      <option value="">Select a shop</option>
                      {shops.map((s) => (
                        <option key={s.shopId} value={s.shopId}>
                          {s.shopName} ({s.city})
                        </option>
                      ))}
                    </select>
                    {formErrors.assignedShopId && (
                      <p className="field-error" role="alert">
                        {formErrors.assignedShopId}
                      </p>
                    )}
                  </div>

                  <div className="field-group">
                    <label className="field-label" htmlFor="rel-category">
                      Item category
                    </label>
                    <select
                      id="rel-category"
                      className="field-input"
                      value={categoryId}
                      onChange={(e) => setCategoryId(e.target.value)}
                      disabled={submitting}
                    >
                      <option value="">Select a category</option>
                      {categories.map((cat) => (
                        <option key={cat.id} value={cat.id}>
                          {cat.name}
                        </option>
                      ))}
                    </select>
                    {formErrors.categoryId && (
                      <p className="field-error" role="alert">
                        {formErrors.categoryId}
                      </p>
                    )}
                  </div>
                </div>

                <div className="form-grid-two">
                  <div className="field-group">
                    <label className="field-label" htmlFor="rel-title">
                      Item title
                    </label>
                    <input
                      id="rel-title"
                      type="text"
                      className="field-input"
                      value={itemTitle}
                      onChange={(e) => setItemTitle(e.target.value)}
                      placeholder="e.g. LG 310L Inverter Refrigerator"
                      disabled={submitting}
                    />
                    {formErrors.itemTitle && (
                      <p className="field-error" role="alert">
                        {formErrors.itemTitle}
                      </p>
                    )}
                  </div>

                  <div className="field-group">
                    <label className="field-label" htmlFor="rel-brand">
                      Brand / model <span className="field-optional">(optional)</span>
                    </label>
                    <input
                      id="rel-brand"
                      type="text"
                      className="field-input"
                      value={brandOrModel}
                      onChange={(e) => setBrandOrModel(e.target.value)}
                      disabled={submitting}
                    />
                  </div>
                </div>

                <div className="field-group">
                  <label className="field-label" htmlFor="rel-description">
                    Item description
                  </label>
                  <textarea
                    id="rel-description"
                    className="field-input"
                    rows={3}
                    value={itemDescription}
                    onChange={(e) => setItemDescription(e.target.value)}
                    disabled={submitting}
                  />
                  {formErrors.itemDescription && (
                    <p className="field-error" role="alert">
                      {formErrors.itemDescription}
                    </p>
                  )}
                </div>

                <div className="form-grid-two">
                  <div className="field-group">
                    <label className="field-label" htmlFor="rel-condition">
                      Item condition
                    </label>
                    <select
                      id="rel-condition"
                      className="field-input"
                      value={itemCondition}
                      onChange={(e) => setItemCondition(e.target.value as RelocationItemCondition)}
                      disabled={submitting}
                    >
                      {(Object.keys(RELOCATION_CONDITION_LABELS) as RelocationItemCondition[]).map(
                        (cond) => (
                          <option key={cond} value={cond}>
                            {RELOCATION_CONDITION_LABELS[cond]}
                          </option>
                        ),
                      )}
                    </select>
                  </div>

                  <div className="field-group">
                    <label className="field-label" htmlFor="rel-price">
                      Expected selling price (LKR){' '}
                      <span className="field-optional">(optional)</span>
                    </label>
                    <input
                      id="rel-price"
                      type="number"
                      step="0.01"
                      className="field-input"
                      value={expectedPrice}
                      onChange={(e) => setExpectedPrice(e.target.value)}
                      disabled={submitting}
                    />
                    {formErrors.expectedSellingPrice && (
                      <p className="field-error" role="alert">
                        {formErrors.expectedSellingPrice}
                      </p>
                    )}
                  </div>
                </div>

                <div className="form-grid-two">
                  <div className="field-group">
                    <label className="field-label" htmlFor="rel-defects">
                      Existing defects / damage <span className="field-optional">(optional)</span>
                    </label>
                    <input
                      id="rel-defects"
                      type="text"
                      className="field-input"
                      value={existingDefects}
                      onChange={(e) => setExistingDefects(e.target.value)}
                      disabled={submitting}
                    />
                  </div>
                  <div className="field-group">
                    <label className="field-label" htmlFor="rel-cond-notes">
                      Condition notes <span className="field-optional">(optional)</span>
                    </label>
                    <input
                      id="rel-cond-notes"
                      type="text"
                      className="field-input"
                      value={conditionNotes}
                      onChange={(e) => setConditionNotes(e.target.value)}
                      disabled={submitting}
                    />
                  </div>
                </div>

                <div className="form-grid-two">
                  <div className="field-group">
                    <label className="field-label" htmlFor="rel-contact-name">
                      Preferred contact name
                    </label>
                    <input
                      id="rel-contact-name"
                      type="text"
                      className="field-input"
                      value={contactName}
                      onChange={(e) => setContactName(e.target.value)}
                      disabled={submitting}
                    />
                    {formErrors.contactName && (
                      <p className="field-error" role="alert">
                        {formErrors.contactName}
                      </p>
                    )}
                  </div>
                  <div className="field-group">
                    <label className="field-label" htmlFor="rel-contact-phone">
                      Contact phone number
                    </label>
                    <input
                      id="rel-contact-phone"
                      type="text"
                      className="field-input"
                      value={contactPhone}
                      onChange={(e) => setContactPhone(e.target.value)}
                      disabled={submitting}
                    />
                    {formErrors.contactPhone && (
                      <p className="field-error" role="alert">
                        {formErrors.contactPhone}
                      </p>
                    )}
                  </div>
                </div>

                <div className="form-grid-two">
                  <div className="field-group">
                    <label className="field-label" htmlFor="rel-contact-method">
                      Preferred contact method
                    </label>
                    <select
                      id="rel-contact-method"
                      className="field-input"
                      value={preferredContactMethod}
                      onChange={(e) =>
                        setPreferredContactMethod(e.target.value as PreferredContactMethod)
                      }
                      disabled={submitting}
                    >
                      {(Object.keys(CONTACT_METHOD_LABELS) as PreferredContactMethod[]).map((m) => (
                        <option key={m} value={m}>
                          {CONTACT_METHOD_LABELS[m]}
                        </option>
                      ))}
                    </select>
                  </div>
                  <div className="field-group">
                    <label className="field-label" htmlFor="rel-city">
                      Collection city
                    </label>
                    <input
                      id="rel-city"
                      type="text"
                      className="field-input"
                      value={collectionCity}
                      onChange={(e) => setCollectionCity(e.target.value)}
                      disabled={submitting}
                    />
                    {formErrors.collectionCity && (
                      <p className="field-error" role="alert">
                        {formErrors.collectionCity}
                      </p>
                    )}
                  </div>
                </div>

                <div className="field-group">
                  <label className="field-label" htmlFor="rel-address">
                    Collection address
                  </label>
                  <input
                    id="rel-address"
                    type="text"
                    className="field-input"
                    value={collectionAddress}
                    onChange={(e) => setCollectionAddress(e.target.value)}
                    disabled={submitting}
                  />
                  {formErrors.collectionAddress && (
                    <p className="field-error" role="alert">
                      {formErrors.collectionAddress}
                    </p>
                  )}
                </div>

                <div className="form-grid-two">
                  <div className="field-group">
                    <label className="field-label" htmlFor="rel-instructions">
                      Collection instructions <span className="field-optional">(optional)</span>
                    </label>
                    <input
                      id="rel-instructions"
                      type="text"
                      className="field-input"
                      value={collectionInstructions}
                      onChange={(e) => setCollectionInstructions(e.target.value)}
                      disabled={submitting}
                    />
                  </div>
                  <div className="field-group">
                    <label className="field-label" htmlFor="rel-notes">
                      Additional notes <span className="field-optional">(optional)</span>
                    </label>
                    <input
                      id="rel-notes"
                      type="text"
                      className="field-input"
                      value={additionalNotes}
                      onChange={(e) => setAdditionalNotes(e.target.value)}
                      disabled={submitting}
                    />
                  </div>
                </div>

                <div className="field-group">
                  <label className="field-label" htmlFor="rel-photos">
                    Item photographs (JPEG/PNG/WebP, up to 8)
                  </label>
                  <input
                    id="rel-photos"
                    type="file"
                    accept="image/jpeg,image/png,image/webp"
                    multiple
                    className="field-input"
                    onChange={handleFileChange}
                    disabled={submitting}
                  />
                  {selectedFiles.length > 0 && (
                    <div className="item-thumb-strip">
                      {selectedFiles.map((item, idx) => (
                        <div key={`${item.file.name}-${idx}`} className="relocation-preview-tile">
                          <img
                            src={item.previewUrl}
                            alt={`Preview ${item.file.name}`}
                            className="relocation-preview-img"
                          />
                          <button
                            type="button"
                            className="btn-link-remove"
                            onClick={() => removeSelectedFile(idx)}
                          >
                            Remove
                          </button>
                        </div>
                      ))}
                    </div>
                  )}
                </div>

                <div className="panel-actions">
                  <button type="submit" className="btn btn-primary" disabled={submitting}>
                    {submitting ? 'Submitting item...' : 'Submit item for shop review'}
                  </button>
                </div>
              </form>
            )}
          </div>

          <div className="account-panel">
            <div className="shop-detail-head">
              <h2 className="panel-title">My Relocation Submissions</h2>
              <div className="shop-detail-actions">
                <label className="field-label" htmlFor="seller-status-filter">
                  Status
                </label>
                <select
                  id="seller-status-filter"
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
              <p className="empty-state">You have no relocation submissions yet.</p>
            ) : (
              <div className="comparison-table-wrap">
                <table className="comparison-table">
                  <thead>
                    <tr>
                      <th scope="col">Reference</th>
                      <th scope="col">Item</th>
                      <th scope="col">Assigned Shop</th>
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
                        <td>{sub.assignedShopName}</td>
                        <td>
                          {sub.expectedSellingPrice != null
                            ? formatCurrency(sub.expectedSellingPrice)
                            : 'Open to offer'}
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
                            View details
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
                {selectedDetail.withdrawable && (
                  <button
                    type="button"
                    className="btn btn-danger-outline btn-sm"
                    onClick={() => void handleWithdraw()}
                    disabled={actionBusy}
                  >
                    Withdraw submission
                  </button>
                )}
              </div>

              {selectedDetail.convertedRentalItemId && (
                <div className="alert alert-success" role="status">
                  Acquisition completed: converted to shop inventory item{' '}
                  <strong>{selectedDetail.convertedRentalItemName}</strong> by{' '}
                  {selectedDetail.convertedByName}.
                </div>
              )}

              {selectedDetail.status === 'MORE_INFORMATION_REQUIRED' && (
                <div className="condition-summary-block">
                  <h3 className="panel-title">Shop Requested Additional Information</h3>
                  <p className="field-hint">
                    <strong>Shop request:</strong> {selectedDetail.latestInfoRequest}
                  </p>
                  <form className="auth-form" onSubmit={handleProvideMoreInfo} noValidate>
                    <div className="field-group">
                      <label className="field-label" htmlFor="seller-info-response">
                        Your response
                      </label>
                      <textarea
                        id="seller-info-response"
                        className="field-input"
                        rows={2}
                        value={infoResponseText}
                        onChange={(e) => setInfoResponseText(e.target.value)}
                        disabled={actionBusy}
                      />
                    </div>
                    <button type="submit" className="btn btn-primary btn-sm" disabled={actionBusy}>
                      {actionBusy ? 'Sending...' : 'Send additional information'}
                    </button>
                  </form>
                </div>
              )}

              <div className="condition-summary-block">
                <h3 className="panel-title">Offers Received</h3>
                {selectedDetail.offers.length === 0 ? (
                  <p className="field-hint">No offers have been made by the shop yet.</p>
                ) : (
                  <>
                    {selectedDetail.offers.some((o) => o.status === 'PENDING') && (
                      <div className="field-group">
                        <label className="field-label" htmlFor="seller-offer-note">
                          Response note <span className="field-optional">(optional)</span>
                        </label>
                        <input
                          id="seller-offer-note"
                          type="text"
                          className="field-input"
                          value={offerNote}
                          onChange={(e) => setOfferNote(e.target.value)}
                          disabled={actionBusy}
                        />
                      </div>
                    )}
                    {selectedDetail.offers.map((offer) => (
                      <div key={offer.id} className="condition-summary-block">
                        <div className="shop-detail-head">
                          <div>
                            <strong>{formatCurrency(offer.offerAmount)}</strong> · {offer.shopName}{' '}
                            · <span className="status-pill status-pending">{offer.status}</span>
                            {offer.offerNotes && (
                              <div className="field-hint">{offer.offerNotes}</div>
                            )}
                          </div>
                          {offer.status === 'PENDING' && selectedDetail.status === 'OFFER_MADE' && (
                            <div className="shop-detail-actions">
                              <button
                                type="button"
                                className="btn btn-primary btn-sm"
                                onClick={() => void handleOfferDecision(offer.id, 'accept')}
                                disabled={actionBusy}
                              >
                                Accept offer
                              </button>
                              <button
                                type="button"
                                className="btn btn-danger-outline btn-sm"
                                onClick={() => void handleOfferDecision(offer.id, 'decline')}
                                disabled={actionBusy}
                              >
                                Decline offer
                              </button>
                            </div>
                          )}
                        </div>
                      </div>
                    ))}
                  </>
                )}
              </div>

              {selectedDetail.decisions.length > 0 && (
                <div className="condition-summary-block">
                  <h3 className="panel-title">Shop Decisions</h3>
                  <ul className="status-timeline">
                    {selectedDetail.decisions.map((d) => (
                      <li key={d.id} className="status-timeline-item">
                        <strong>{RELOCATION_DECISION_LABELS[d.decisionType]}</strong> ·{' '}
                        {d.decidedByName} · {new Date(d.decidedAt).toLocaleString()}
                        {d.reason && <p className="status-timeline-note">{d.reason}</p>}
                      </li>
                    ))}
                  </ul>
                </div>
              )}

              <div className="condition-summary-block">
                <h3 className="panel-title">Submission Status History</h3>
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
