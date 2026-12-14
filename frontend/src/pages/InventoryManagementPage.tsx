import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ConfirmDialog } from '../components/ConfirmDialog'
import { ItemImageManager } from '../components/ItemImageManager'
import { RentalItemForm, type RentalItemFormSubmitValues } from '../components/RentalItemForm'
import { useAuth } from '../context/useAuth'
import { catalogueApi } from '../services/catalogueApi'
import { shopApi } from '../services/shopApi'
import { ApiError } from '../types/auth'
import {
  formatCurrency,
  LISTING_STATUS_LABELS,
  RENTAL_RATE_UNIT_SHORT,
  type ItemCategory,
  type ListingStatus,
  type RentalItem,
  type RentalItemImage,
  type RentalItemOwnerType,
} from '../types/catalogue'
import type { Shop, ShopLocation } from '../types/shop'

type ConfirmAction =
  | { type: 'publish'; item: RentalItem }
  | { type: 'unpublish'; item: RentalItem }
  | { type: 'delete-image'; item: RentalItem; image: RentalItemImage }

function statusPillClass(status: ListingStatus): string {
  switch (status) {
    case 'PUBLISHED':
      return 'status-pill status-pill-approved'
    case 'DRAFT':
      return 'status-pill status-pill-pending'
    case 'UNPUBLISHED':
    case 'DEACTIVATED':
      return 'status-pill status-pill-rejected'
  }
}

export function InventoryManagementPage() {
  const { accessToken, user, logout } = useAuth()
  const navigate = useNavigate()

  const isShopOwner = user?.roles.includes('SHOP_OWNER') ?? false
  const isIndividualLender = user?.roles.includes('INDIVIDUAL_LENDER') ?? false
  const isAdminOnly =
    (user?.roles.includes('ADMIN') ?? false) && !isShopOwner && !isIndividualLender
  const canCreate = isShopOwner || isIndividualLender
  const defaultOwnerType: RentalItemOwnerType = isShopOwner ? 'SHOP' : 'INDIVIDUAL_LENDER'

  const [categories, setCategories] = useState<ItemCategory[]>([])
  const [shops, setShops] = useState<Shop[]>([])
  const [locationsByShopId, setLocationsByShopId] = useState<Record<string, ShopLocation[]>>({})
  const [items, setItems] = useState<RentalItem[]>([])
  const [selectedItemId, setSelectedItemId] = useState<string | null>(null)
  const [selectedCreateShopId, setSelectedCreateShopId] = useState<string>('')

  const [loading, setLoading] = useState(true)
  const [showCreateForm, setShowCreateForm] = useState(false)
  const [editingItem, setEditingItem] = useState(false)
  const [savingItem, setSavingItem] = useState(false)
  const [uploadingImages, setUploadingImages] = useState(false)
  const [deletingImageId, setDeletingImageId] = useState<string | null>(null)
  const [confirmAction, setConfirmAction] = useState<ConfirmAction | null>(null)
  const [confirming, setConfirming] = useState(false)

  const [serverFieldErrors, setServerFieldErrors] = useState<Record<string, string>>({})
  const [feedback, setFeedback] = useState<{
    kind: 'success' | 'error' | 'info'
    message: string
  } | null>(null)

  const handleApiError = useCallback(
    (error: unknown, fallbackMessage: string) => {
      if (error instanceof ApiError) {
        if (error.status === 401) {
          logout('Your session has expired. Please sign in again.')
          navigate('/login', { replace: true })
          return
        }
        setServerFieldErrors(error.fieldErrors)
        setFeedback({ kind: 'error', message: error.message })
        return
      }
      setFeedback({ kind: 'error', message: fallbackMessage })
    },
    [logout, navigate],
  )

  const loadLocationsForShop = useCallback(
    async (shopId: string) => {
      if (!accessToken || !shopId || locationsByShopId[shopId]) {
        return
      }
      try {
        const fetched = await shopApi.listLocations(accessToken, shopId)
        setLocationsByShopId((prev) => ({ ...prev, [shopId]: fetched }))
      } catch (error) {
        if (error instanceof ApiError && error.status === 401) {
          logout('Your session has expired. Please sign in again.')
          navigate('/login', { replace: true })
        }
      }
    },
    [accessToken, locationsByShopId, logout, navigate],
  )

  const loadInventoryData = useCallback(async () => {
    if (!accessToken) {
      return
    }
    setLoading(true)
    setFeedback(null)
    try {
      const [fetchedCategories, fetchedItems, fetchedShops] = await Promise.all([
        catalogueApi.listCategories(accessToken),
        catalogueApi.listItems(accessToken),
        isShopOwner ? shopApi.listShops(accessToken) : Promise.resolve([] as Shop[]),
      ])

      setCategories(fetchedCategories)
      setItems(fetchedItems)
      setShops(fetchedShops)

      const firstActiveShop = fetchedShops.find((s) => s.status === 'ACTIVE')
      if (firstActiveShop) {
        setSelectedCreateShopId(firstActiveShop.id)
        try {
          const locs = await shopApi.listLocations(accessToken, firstActiveShop.id)
          setLocationsByShopId((prev) => ({ ...prev, [firstActiveShop.id]: locs }))
        } catch {
          // Optional branch list; ignore transient fetch failure here.
        }
      }

      setSelectedItemId((current) => {
        if (current && fetchedItems.some((item) => item.id === current)) {
          return current
        }
        return fetchedItems[0]?.id ?? null
      })
    } catch (error) {
      handleApiError(error, 'Unable to load rental inventory.')
    } finally {
      setLoading(false)
    }
  }, [accessToken, handleApiError, isShopOwner])

  useEffect(() => {
    void loadInventoryData()
  }, [loadInventoryData])

  const selectedItem = items.find((item) => item.id === selectedItemId) ?? null

  useEffect(() => {
    if (selectedItem?.shopId && isShopOwner) {
      void loadLocationsForShop(selectedItem.shopId)
    }
  }, [isShopOwner, loadLocationsForShop, selectedItem?.shopId])

  const replaceItemInState = (updated: RentalItem) => {
    setItems((prev) => prev.map((item) => (item.id === updated.id ? updated : item)))
  }

  const handleCreateItem = async (values: RentalItemFormSubmitValues) => {
    if (!accessToken) return
    setSavingItem(true)
    setFeedback(null)
    setServerFieldErrors({})
    try {
      let created = await catalogueApi.createItem(accessToken, {
        ownerType: values.ownerType,
        shopId: values.shopId,
        shopLocationId: values.shopLocationId,
        categoryId: values.categoryId,
        name: values.name,
        description: values.description,
        rentalRate: values.rentalRate,
        rentalRateUnit: values.rentalRateUnit,
        refundableDeposit: values.refundableDeposit,
        totalQuantity: values.totalQuantity,
        condition: values.condition,
      })

      let imageUploadWarning: string | null = null
      if (values.initialFiles.length > 0) {
        try {
          const uploadedImages = await catalogueApi.uploadImages(
            accessToken,
            created.id,
            values.initialFiles,
          )
          created = { ...created, images: uploadedImages }
        } catch (uploadError) {
          imageUploadWarning =
            uploadError instanceof ApiError
              ? uploadError.message
              : 'Item was saved, but uploading initial photos failed.'
        }
      }

      setItems((prev) => [created, ...prev])
      setSelectedItemId(created.id)
      setShowCreateForm(false)
      if (imageUploadWarning) {
        setFeedback({
          kind: 'info',
          message: `Rental item "${created.name}" was created as Draft, but photo upload reported: ${imageUploadWarning}`,
        })
      } else {
        setFeedback({
          kind: 'success',
          message: `Rental item "${created.name}" created as Draft. Review details and publish when ready.`,
        })
      }
    } catch (error) {
      handleApiError(error, 'Unable to create rental item.')
    } finally {
      setSavingItem(false)
    }
  }

  const handleUpdateItem = async (values: RentalItemFormSubmitValues) => {
    if (!accessToken || !selectedItem) return
    setSavingItem(true)
    setFeedback(null)
    setServerFieldErrors({})
    try {
      const updated = await catalogueApi.updateItem(accessToken, selectedItem.id, {
        shopLocationId: values.shopLocationId,
        categoryId: values.categoryId,
        name: values.name,
        description: values.description,
        rentalRate: values.rentalRate,
        rentalRateUnit: values.rentalRateUnit,
        refundableDeposit: values.refundableDeposit,
        totalQuantity: values.totalQuantity,
        condition: values.condition,
      })
      replaceItemInState(updated)
      setEditingItem(false)
      setFeedback({
        kind: 'success',
        message: `Rental item "${updated.name}" updated.`,
      })
    } catch (error) {
      handleApiError(error, 'Unable to update rental item.')
    } finally {
      setSavingItem(false)
    }
  }

  const handleUploadImages = async (files: File[]) => {
    if (!accessToken || !selectedItem) return
    setUploadingImages(true)
    setFeedback(null)
    try {
      const addedImages = await catalogueApi.uploadImages(accessToken, selectedItem.id, files)
      const updatedItem: RentalItem = {
        ...selectedItem,
        images: [...selectedItem.images, ...addedImages],
      }
      replaceItemInState(updatedItem)
      setFeedback({
        kind: 'success',
        message: `Uploaded ${addedImages.length} photo${addedImages.length === 1 ? '' : 's'} to "${selectedItem.name}".`,
      })
    } catch (error) {
      handleApiError(error, 'Unable to upload item photos.')
    } finally {
      setUploadingImages(false)
    }
  }

  const handleConfirmAction = async () => {
    if (!accessToken || !confirmAction) return
    setConfirming(true)
    setFeedback(null)
    try {
      if (confirmAction.type === 'publish') {
        const published = await catalogueApi.publishItem(accessToken, confirmAction.item.id)
        replaceItemInState(published)
        setFeedback({
          kind: 'success',
          message: `"${published.name}" is now published.`,
        })
      } else if (confirmAction.type === 'unpublish') {
        const unpublished = await catalogueApi.unpublishItem(accessToken, confirmAction.item.id)
        replaceItemInState(unpublished)
        setFeedback({
          kind: 'info',
          message: `"${unpublished.name}" has been unpublished.`,
        })
      } else if (confirmAction.type === 'delete-image') {
        setDeletingImageId(confirmAction.image.id)
        await catalogueApi.deleteImage(accessToken, confirmAction.item.id, confirmAction.image.id)
        const updatedItem: RentalItem = {
          ...confirmAction.item,
          images: confirmAction.item.images.filter((img) => img.id !== confirmAction.image.id),
        }
        replaceItemInState(updatedItem)
        setFeedback({
          kind: 'info',
          message: `Removed photo "${confirmAction.image.originalFilename}".`,
        })
      }
      setConfirmAction(null)
    } catch (error) {
      setConfirmAction(null)
      handleApiError(error, 'Unable to complete the requested action.')
    } finally {
      setConfirming(false)
      setDeletingImageId(null)
    }
  }

  const activeShopsCount = shops.filter((shop) => shop.status === 'ACTIVE').length

  return (
    <section
      className="dashboard-card shop-management-card"
      aria-labelledby="inventory-management-heading"
    >
      <div className="profile-header-row">
        <div>
          <p className="eyebrow">
            {isAdminOnly ? 'ADMIN OVERSIGHT' : 'PROVIDER INVENTORY CATALOGUE'}
          </p>
          <h1 id="inventory-management-heading" className="dashboard-title">
            Rental Inventory
          </h1>
          <p className="dashboard-summary">
            {isAdminOnly
              ? 'Review provider rental items across Lendivo and unpublish listings when required.'
              : 'Create rental items, manage pricing and pre-rental condition notes, upload photos, and control listing visibility.'}
          </p>
        </div>

        {canCreate && !showCreateForm && (
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => {
              setShowCreateForm(true)
              setEditingItem(false)
              setServerFieldErrors({})
              setFeedback(null)
            }}
          >
            Add rental item
          </button>
        )}
      </div>

      {feedback && (
        <div
          className={`alert alert-${feedback.kind}`}
          role={feedback.kind === 'error' ? 'alert' : 'status'}
        >
          {feedback.message}
        </div>
      )}

      {isShopOwner && !loading && activeShopsCount === 0 && !isIndividualLender && (
        <div className="alert alert-info" role="status">
          You need at least one active rental shop before listing shop inventory.{' '}
          <Link to="/shops">Manage rental shops</Link>.
        </div>
      )}

      {showCreateForm && canCreate && (
        <div className="account-panel shop-form-panel">
          <h2 className="panel-title">Add rental item</h2>
          <RentalItemForm
            mode="create"
            defaultOwnerType={defaultOwnerType}
            allowOwnerTypeSwitch={isShopOwner && isIndividualLender}
            shops={shops}
            shopLocations={selectedCreateShopId ? locationsByShopId[selectedCreateShopId] ?? [] : []}
            onShopChange={(nextShopId) => {
              setSelectedCreateShopId(nextShopId)
              void loadLocationsForShop(nextShopId)
            }}
            categories={categories}
            submitting={savingItem}
            serverFieldErrors={serverFieldErrors}
            submitLabel="Create rental item"
            onSubmit={handleCreateItem}
            onCancel={() => {
              setShowCreateForm(false)
              setServerFieldErrors({})
            }}
          />
        </div>
      )}

      {loading ? (
        <p className="field-hint">Loading rental inventory...</p>
      ) : items.length === 0 ? (
        <div className="empty-state-panel">
          <h2>No rental items yet</h2>
          <p>
            {isAdminOnly
              ? 'No providers have created rental items yet.'
              : 'Add your first rental item to start building your catalogue.'}
          </p>
        </div>
      ) : (
        <div className="shop-workspace">
          <aside className="shop-list" aria-label="Your rental items">
            {items.map((item) => (
              <button
                key={item.id}
                type="button"
                className={`shop-list-item${item.id === selectedItem?.id ? ' selected' : ''}`}
                onClick={() => {
                  setSelectedItemId(item.id)
                  setEditingItem(false)
                  setServerFieldErrors({})
                }}
              >
                <div className="shop-list-item-head">
                  <span className="shop-list-item-name">{item.name}</span>
                  <span className={statusPillClass(item.listingStatus)}>
                    {LISTING_STATUS_LABELS[item.listingStatus]}
                  </span>
                </div>
                <span className="shop-list-item-meta">{item.categoryName}</span>
                <span className="shop-list-item-meta">
                  {formatCurrency(item.rentalRate)} / {RENTAL_RATE_UNIT_SHORT[item.rentalRateUnit]} ·
                  Qty {item.totalQuantity}
                </span>
              </button>
            ))}
          </aside>

          {selectedItem && (
            <div className="shop-detail-pane">
              <div className="account-panel">
                <div className="shop-detail-head">
                  <div>
                    <div className="shop-detail-title-row">
                      <h2 className="panel-title">{selectedItem.name}</h2>
                      <span className={statusPillClass(selectedItem.listingStatus)}>
                        {LISTING_STATUS_LABELS[selectedItem.listingStatus]}
                      </span>
                      <span className="role-badge">
                        {selectedItem.ownerType === 'SHOP' ? 'Rental Shop' : 'Individual Lender'}
                      </span>
                    </div>
                    <p className="field-hint">
                      {selectedItem.categoryName}
                      {selectedItem.locationSummary ? ` · ${selectedItem.locationSummary}` : ''}
                    </p>
                  </div>

                  <div className="shop-detail-actions">
                    {!isAdminOnly && !editingItem && (
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        onClick={() => {
                          setEditingItem(true)
                          setServerFieldErrors({})
                        }}
                      >
                        Edit item
                      </button>
                    )}

                    {!isAdminOnly && selectedItem.listingStatus !== 'PUBLISHED' && (
                      <button
                        type="button"
                        className="btn btn-primary btn-sm"
                        onClick={() => setConfirmAction({ type: 'publish', item: selectedItem })}
                      >
                        Publish
                      </button>
                    )}

                    {selectedItem.listingStatus === 'PUBLISHED' && (
                      <button
                        type="button"
                        className="btn btn-danger-outline btn-sm"
                        onClick={() => setConfirmAction({ type: 'unpublish', item: selectedItem })}
                      >
                        Unpublish
                      </button>
                    )}
                  </div>
                </div>

                {editingItem ? (
                  <div className="inline-edit-block">
                    <RentalItemForm
                      mode="edit"
                      defaultOwnerType={selectedItem.ownerType}
                      shops={shops}
                      shopLocations={
                        selectedItem.shopId ? locationsByShopId[selectedItem.shopId] ?? [] : []
                      }
                      categories={categories}
                      initialValues={selectedItem}
                      submitting={savingItem}
                      serverFieldErrors={serverFieldErrors}
                      submitLabel="Save changes"
                      onSubmit={handleUpdateItem}
                      onCancel={() => {
                        setEditingItem(false)
                        setServerFieldErrors({})
                      }}
                    />
                  </div>
                ) : (
                  <>
                    <dl className="account-details shop-details-grid">
                      <div>
                        <dt>Rental rate</dt>
                        <dd>
                          {formatCurrency(selectedItem.rentalRate)} /{' '}
                          {RENTAL_RATE_UNIT_SHORT[selectedItem.rentalRateUnit]}
                        </dd>
                      </div>
                      <div>
                        <dt>Refundable deposit</dt>
                        <dd>{formatCurrency(selectedItem.refundableDeposit)}</dd>
                      </div>
                      <div>
                        <dt>Total quantity</dt>
                        <dd>{selectedItem.totalQuantity}</dd>
                      </div>
                      <div>
                        <dt>Category</dt>
                        <dd>{selectedItem.categoryName}</dd>
                      </div>
                      {selectedItem.shopName && (
                        <div>
                          <dt>Shop</dt>
                          <dd>{selectedItem.shopName}</dd>
                        </div>
                      )}
                      {selectedItem.locationSummary && (
                        <div>
                          <dt>Location</dt>
                          <dd>{selectedItem.locationSummary}</dd>
                        </div>
                      )}
                      <div className="detail-span-full">
                        <dt>Description</dt>
                        <dd>{selectedItem.description}</dd>
                      </div>
                    </dl>

                    <div className="condition-summary-block">
                      <h3 className="panel-title">Pre-rental condition baseline</h3>
                      {selectedItem.condition &&
                      (selectedItem.condition.preExistingDamage ||
                        selectedItem.condition.wearAndTear ||
                        selectedItem.condition.missingAccessories ||
                        selectedItem.condition.specialNotes) ? (
                        <dl className="account-details">
                          {selectedItem.condition.preExistingDamage && (
                            <div>
                              <dt>Pre-existing damage</dt>
                              <dd>{selectedItem.condition.preExistingDamage}</dd>
                            </div>
                          )}
                          {selectedItem.condition.wearAndTear && (
                            <div>
                              <dt>Wear and tear</dt>
                              <dd>{selectedItem.condition.wearAndTear}</dd>
                            </div>
                          )}
                          {selectedItem.condition.missingAccessories && (
                            <div>
                              <dt>Missing accessories</dt>
                              <dd>{selectedItem.condition.missingAccessories}</dd>
                            </div>
                          )}
                          {selectedItem.condition.specialNotes && (
                            <div className="detail-span-full">
                              <dt>Special notes</dt>
                              <dd>{selectedItem.condition.specialNotes}</dd>
                            </div>
                          )}
                        </dl>
                      ) : (
                        <p className="field-hint">
                          No pre-rental condition notes recorded yet. Use &ldquo;Edit item&rdquo; to
                          document existing wear, missing accessories, or care instructions.
                        </p>
                      )}
                    </div>
                  </>
                )}
              </div>

              <ItemImageManager
                images={selectedItem.images}
                canModify={!isAdminOnly}
                uploading={uploadingImages}
                deletingImageId={deletingImageId}
                onUpload={handleUploadImages}
                onRequestDelete={(image) =>
                  setConfirmAction({ type: 'delete-image', item: selectedItem, image })
                }
              />
            </div>
          )}
        </div>
      )}

      {confirmAction?.type === 'publish' && (
        <ConfirmDialog
          title="Publish rental item?"
          message={`Publishing "${confirmAction.item.name}" marks this listing as live in the rental catalogue. Only approved providers can publish listings.`}
          confirmLabel="Publish item"
          confirmingLabel="Publishing..."
          confirmVariant="primary"
          confirming={confirming}
          onConfirm={handleConfirmAction}
          onCancel={() => setConfirmAction(null)}
        />
      )}

      {confirmAction?.type === 'unpublish' && (
        <ConfirmDialog
          title="Unpublish rental item?"
          message={`Unpublishing "${confirmAction.item.name}" removes it from active published listings. You can publish it again later.`}
          confirmLabel="Unpublish item"
          confirmingLabel="Unpublishing..."
          confirmVariant="danger"
          confirming={confirming}
          onConfirm={handleConfirmAction}
          onCancel={() => setConfirmAction(null)}
        />
      )}

      {confirmAction?.type === 'delete-image' && (
        <ConfirmDialog
          title="Remove item photo?"
          message={`Remove "${confirmAction.image.originalFilename}" from "${confirmAction.item.name}"? This deletes the photo from object storage.`}
          confirmLabel="Remove photo"
          confirmingLabel="Removing..."
          confirmVariant="danger"
          confirming={confirming}
          onConfirm={handleConfirmAction}
          onCancel={() => setConfirmAction(null)}
        />
      )}
    </section>
  )
}
