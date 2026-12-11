import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ConfirmDialog } from '../components/ConfirmDialog'
import { ShopForm } from '../components/ShopForm'
import { ShopLocationForm } from '../components/ShopLocationForm'
import { useAuth } from '../context/useAuth'
import { providerApi } from '../services/providerApi'
import { shopApi } from '../services/shopApi'
import { ApiError } from '../types/auth'
import type { ProviderOnboardingStatus } from '../types/provider'
import type {
  Shop,
  ShopFormValues,
  ShopLocation,
  ShopLocationFormValues,
} from '../types/shop'

const EMPTY_SHOP_FORM: ShopFormValues = {
  name: '',
  description: '',
  contactPhone: '',
  contactEmail: '',
  rentalTerms: '',
}

const EMPTY_LOCATION_FORM: ShopLocationFormValues = {
  locationName: '',
  addressLine: '',
  city: '',
  district: '',
  latitude: '',
  longitude: '',
  contactPhone: '',
  operatingHours: '',
  primaryLocation: false,
}

type PendingDeactivation =
  | { kind: 'shop'; shop: Shop }
  | { kind: 'location'; shopId: string; location: ShopLocation }

export function ShopManagementPage() {
  const { user, accessToken, logout, hasRole } = useAuth()
  const navigate = useNavigate()

  const isShopOwner = hasRole('SHOP_OWNER')
  const isAdmin = hasRole('ADMIN')

  const [approvalStatus, setApprovalStatus] = useState<ProviderOnboardingStatus | null>(null)
  const [shops, setShops] = useState<Shop[]>([])
  const [selectedShopId, setSelectedShopId] = useState<string | null>(null)
  const [locations, setLocations] = useState<ShopLocation[]>([])

  const [loadingPage, setLoadingPage] = useState(true)
  const [loadingLocations, setLoadingLocations] = useState(false)
  const [pageError, setPageError] = useState<string | null>(null)
  const [feedback, setFeedback] = useState<string | null>(null)

  const [creatingShop, setCreatingShop] = useState(false)
  const [editingShop, setEditingShop] = useState<Shop | null>(null)
  const [savingShop, setSavingShop] = useState(false)
  const [shopFormError, setShopFormError] = useState<string | null>(null)
  const [shopFieldErrors, setShopFieldErrors] = useState<Record<string, string>>({})

  const [addingLocation, setAddingLocation] = useState(false)
  const [editingLocation, setEditingLocation] = useState<ShopLocation | null>(null)
  const [savingLocation, setSavingLocation] = useState(false)
  const [locationFormError, setLocationFormError] = useState<string | null>(null)
  const [locationFieldErrors, setLocationFieldErrors] = useState<Record<string, string>>({})

  const [pendingDeactivation, setPendingDeactivation] = useState<PendingDeactivation | null>(null)
  const [deactivating, setDeactivating] = useState(false)

  const handleAuthError = useCallback(
    (error: unknown): boolean => {
      if (error instanceof ApiError && error.status === 401) {
        logout(error.message)
        navigate('/login', { replace: true })
        return true
      }
      return false
    },
    [logout, navigate],
  )

  const loadLocations = useCallback(
    async (shopId: string) => {
      if (!accessToken) {
        return
      }
      setLoadingLocations(true)
      try {
        const list = await shopApi.listLocations(accessToken, shopId)
        setLocations(list)
      } catch (error) {
        if (!handleAuthError(error)) {
          setPageError(
            error instanceof ApiError ? error.message : 'Unable to load shop locations right now.',
          )
        }
      } finally {
        setLoadingLocations(false)
      }
    },
    [accessToken, handleAuthError],
  )

  useEffect(() => {
    if (!accessToken) {
      setLoadingPage(false)
      return
    }

    let active = true
    setLoadingPage(true)
    setPageError(null)

    const init = async () => {
      try {
        if (isShopOwner && !isAdmin) {
          const status = await providerApi.getStatus(accessToken, 'SHOP_OWNER')
          if (!active) {
            return
          }
          setApprovalStatus(status)
          if (!status.hasProfile || status.verificationStatus !== 'APPROVED') {
            setLoadingPage(false)
            return
          }
        }

        const list = await shopApi.listShops(accessToken)
        if (!active) {
          return
        }
        setShops(list)
        if (list.length > 0) {
          setSelectedShopId(list[0].id)
          const firstLocations = await shopApi.listLocations(accessToken, list[0].id)
          if (active) {
            setLocations(firstLocations)
          }
        }
      } catch (error) {
        if (!active) {
          return
        }
        if (!handleAuthError(error)) {
          setPageError(
            error instanceof ApiError ? error.message : 'Unable to load rental shops right now.',
          )
        }
      } finally {
        if (active) {
          setLoadingPage(false)
        }
      }
    }

    void init()
    return () => {
      active = false
    }
  }, [accessToken, isShopOwner, isAdmin, handleAuthError])

  const selectedShop = shops.find((shop) => shop.id === selectedShopId) ?? null

  const handleSelectShop = async (shop: Shop) => {
    setSelectedShopId(shop.id)
    setEditingShop(null)
    setAddingLocation(false)
    setEditingLocation(null)
    setPageError(null)
    await loadLocations(shop.id)
  }

  const handleCreateShop = async (values: ShopFormValues) => {
    if (!accessToken) {
      return
    }
    setSavingShop(true)
    setShopFormError(null)
    setShopFieldErrors({})
    setFeedback(null)

    try {
      const created = await shopApi.createShop(accessToken, {
        name: values.name,
        description: values.description,
        contactPhone: values.contactPhone,
        contactEmail: values.contactEmail,
        rentalTerms: values.rentalTerms,
      })
      setShops((prev) => [created, ...prev])
      setSelectedShopId(created.id)
      setLocations([])
      setCreatingShop(false)
      setFeedback(`Shop "${created.name}" created successfully.`)
    } catch (error) {
      if (handleAuthError(error)) {
        return
      }
      if (error instanceof ApiError) {
        setShopFormError(error.message)
        setShopFieldErrors(error.fieldErrors)
      } else {
        setShopFormError('Unable to create the shop right now.')
      }
    } finally {
      setSavingShop(false)
    }
  }

  const handleUpdateShop = async (values: ShopFormValues) => {
    if (!accessToken || !editingShop) {
      return
    }
    setSavingShop(true)
    setShopFormError(null)
    setShopFieldErrors({})
    setFeedback(null)

    try {
      const updated = await shopApi.updateShop(accessToken, editingShop.id, {
        name: values.name,
        description: values.description,
        contactPhone: values.contactPhone,
        contactEmail: values.contactEmail,
        rentalTerms: values.rentalTerms,
      })
      setShops((prev) => prev.map((s) => (s.id === updated.id ? updated : s)))
      setEditingShop(null)
      setFeedback(`Shop "${updated.name}" updated successfully.`)
    } catch (error) {
      if (handleAuthError(error)) {
        return
      }
      if (error instanceof ApiError) {
        setShopFormError(error.message)
        setShopFieldErrors(error.fieldErrors)
      } else {
        setShopFormError('Unable to update the shop right now.')
      }
    } finally {
      setSavingShop(false)
    }
  }

  const parseCoordinate = (raw: string): number | undefined => {
    const trimmed = raw.trim()
    return trimmed.length > 0 ? Number(trimmed) : undefined
  }

  const handleAddLocation = async (values: ShopLocationFormValues) => {
    if (!accessToken || !selectedShop) {
      return
    }
    setSavingLocation(true)
    setLocationFormError(null)
    setLocationFieldErrors({})
    setFeedback(null)

    try {
      const created = await shopApi.addLocation(accessToken, selectedShop.id, {
        locationName: values.locationName,
        addressLine: values.addressLine,
        city: values.city,
        district: values.district,
        latitude: parseCoordinate(values.latitude),
        longitude: parseCoordinate(values.longitude),
        contactPhone: values.contactPhone,
        operatingHours: values.operatingHours,
        primaryLocation: values.primaryLocation,
      })
      setAddingLocation(false)
      setFeedback(`Location "${created.locationName}" added successfully.`)
      await loadLocations(selectedShop.id)
    } catch (error) {
      if (handleAuthError(error)) {
        return
      }
      if (error instanceof ApiError) {
        setLocationFormError(error.message)
        setLocationFieldErrors(error.fieldErrors)
      } else {
        setLocationFormError('Unable to add the location right now.')
      }
    } finally {
      setSavingLocation(false)
    }
  }

  const handleUpdateLocation = async (values: ShopLocationFormValues) => {
    if (!accessToken || !selectedShop || !editingLocation) {
      return
    }
    setSavingLocation(true)
    setLocationFormError(null)
    setLocationFieldErrors({})
    setFeedback(null)

    try {
      const updated = await shopApi.updateLocation(
        accessToken,
        selectedShop.id,
        editingLocation.id,
        {
          locationName: values.locationName,
          addressLine: values.addressLine,
          city: values.city,
          district: values.district,
          latitude: parseCoordinate(values.latitude),
          longitude: parseCoordinate(values.longitude),
          contactPhone: values.contactPhone,
          operatingHours: values.operatingHours,
          primaryLocation: values.primaryLocation,
        },
      )
      setEditingLocation(null)
      setFeedback(`Location "${updated.locationName}" updated successfully.`)
      await loadLocations(selectedShop.id)
    } catch (error) {
      if (handleAuthError(error)) {
        return
      }
      if (error instanceof ApiError) {
        setLocationFormError(error.message)
        setLocationFieldErrors(error.fieldErrors)
      } else {
        setLocationFormError('Unable to update the location right now.')
      }
    } finally {
      setSavingLocation(false)
    }
  }

  const handleConfirmDeactivation = async () => {
    if (!accessToken || !pendingDeactivation) {
      return
    }
    setDeactivating(true)
    setPageError(null)
    setFeedback(null)

    try {
      if (pendingDeactivation.kind === 'shop') {
        const updated = await shopApi.deactivateShop(accessToken, pendingDeactivation.shop.id)
        setShops((prev) => prev.map((s) => (s.id === updated.id ? updated : s)))
        setEditingShop(null)
        setAddingLocation(false)
        setEditingLocation(null)
        setFeedback(`Shop "${updated.name}" has been deactivated.`)
      } else {
        const updated = await shopApi.deactivateLocation(
          accessToken,
          pendingDeactivation.shopId,
          pendingDeactivation.location.id,
        )
        setEditingLocation(null)
        setFeedback(`Location "${updated.locationName}" has been deactivated.`)
        await loadLocations(pendingDeactivation.shopId)
      }
      setPendingDeactivation(null)
    } catch (error) {
      if (!handleAuthError(error)) {
        setPageError(
          error instanceof ApiError ? error.message : 'Unable to complete deactivation.',
        )
      }
      setPendingDeactivation(null)
    } finally {
      setDeactivating(false)
    }
  }

  if (loadingPage) {
    return (
      <section className="dashboard-card">
        <p className="loading-state" role="status">
          Loading shop management...
        </p>
      </section>
    )
  }

  if (isShopOwner && !isAdmin && (!approvalStatus?.hasProfile || approvalStatus.verificationStatus !== 'APPROVED')) {
    return (
      <section className="dashboard-card" aria-labelledby="shop-approval-required-heading">
        <p className="eyebrow">SHOP MANAGEMENT</p>
        <h1 id="shop-approval-required-heading" className="dashboard-title">
          Shop Owner approval required
        </h1>
        <p className="dashboard-summary">
          {!approvalStatus?.hasProfile
            ? 'Complete your Shop Owner provider profile first. Once an administrator approves your profile, you can create and manage rental shops and branch locations here.'
            : `Your Shop Owner profile status is currently ${approvalStatus.verificationStatus}. Only approved shop owners can create and manage rental shops.`}
        </p>
        <div className="status-actions">
          <Link to="/provider/profile" className="btn btn-primary">
            {approvalStatus?.hasProfile ? 'View provider profile' : 'Complete provider onboarding'}
          </Link>
        </div>
      </section>
    )
  }

  return (
    <section className="dashboard-card shop-management-card" aria-labelledby="shops-heading">
      <div className="dashboard-header dashboard-header-row">
        <div>
          <p className="eyebrow">{isAdmin && !isShopOwner ? 'ADMIN SHOP OVERSIGHT' : 'SHOP MANAGEMENT'}</p>
          <h1 id="shops-heading" className="dashboard-title">
            Rental Shops &amp; Locations
          </h1>
          <p className="dashboard-summary">
            {isShopOwner
              ? 'Create and manage your rental shops, rental terms, and physical branch locations.'
              : 'Review rental shops and branch locations across the Lendivo platform.'}
          </p>
        </div>

        {isShopOwner && !creatingShop && (
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => {
              setCreatingShop(true)
              setEditingShop(null)
              setShopFormError(null)
              setShopFieldErrors({})
              setFeedback(null)
            }}
          >
            Add new shop
          </button>
        )}
      </div>

      {feedback && (
        <div className="alert alert-success" role="status">
          {feedback}
        </div>
      )}

      {pageError && (
        <div className="alert alert-error" role="alert">
          {pageError}
        </div>
      )}

      {creatingShop && isShopOwner && (
        <div className="account-panel shop-form-panel">
          <h2 className="panel-title">Create rental shop</h2>
          <ShopForm
            initialValues={{
              ...EMPTY_SHOP_FORM,
              contactEmail: user?.email ?? '',
              contactPhone: user?.phoneNumber ?? '',
            }}
            submitLabel="Create shop"
            submittingLabel="Creating shop..."
            submitting={savingShop}
            serverError={shopFormError}
            serverFieldErrors={shopFieldErrors}
            onSubmit={handleCreateShop}
            onCancel={() => {
              setCreatingShop(false)
              setShopFormError(null)
              setShopFieldErrors({})
            }}
          />
        </div>
      )}

      {shops.length === 0 ? (
        <div className="empty-state-panel">
          <h2>No rental shops yet</h2>
          <p>
            {isShopOwner
              ? 'Create your first rental shop to add contact details, rental terms, and physical branch locations.'
              : 'No rental shops have been created yet.'}
          </p>
        </div>
      ) : (
        <div className="shop-workspace">
          <div className="shop-list" aria-label="Your rental shops">
            {shops.map((shop) => {
              const isSelected = shop.id === selectedShop?.id
              return (
                <button
                  key={shop.id}
                  type="button"
                  className={`shop-list-item${isSelected ? ' selected' : ''}`}
                  onClick={() => void handleSelectShop(shop)}
                >
                  <div className="shop-list-item-head">
                    <span className="shop-list-item-name">{shop.name}</span>
                    <span
                      className={`status-pill ${
                        shop.status === 'ACTIVE' ? 'status-pill-approved' : 'status-pill-rejected'
                      }`}
                    >
                      {shop.status}
                    </span>
                  </div>
                  <span className="shop-list-item-meta">{shop.contactPhone}</span>
                </button>
              )
            })}
          </div>

          {selectedShop && (
            <div className="shop-detail-pane">
              <div className="account-panel">
                <div className="shop-detail-head">
                  <div>
                    <div className="shop-detail-title-row">
                      <h2 className="panel-title">{selectedShop.name}</h2>
                      <span
                        className={`status-pill ${
                          selectedShop.status === 'ACTIVE'
                            ? 'status-pill-approved'
                            : 'status-pill-rejected'
                        }`}
                      >
                        {selectedShop.status}
                      </span>
                    </div>
                    {selectedShop.description && (
                      <p className="dashboard-summary">{selectedShop.description}</p>
                    )}
                  </div>

                  <div className="shop-detail-actions">
                    {isShopOwner && selectedShop.status === 'ACTIVE' && !editingShop && (
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        onClick={() => {
                          setEditingShop(selectedShop)
                          setCreatingShop(false)
                          setShopFormError(null)
                          setShopFieldErrors({})
                        }}
                      >
                        Edit shop
                      </button>
                    )}
                    {selectedShop.status === 'ACTIVE' && (
                      <button
                        type="button"
                        className="btn btn-danger-outline btn-sm"
                        onClick={() =>
                          setPendingDeactivation({ kind: 'shop', shop: selectedShop })
                        }
                      >
                        Deactivate shop
                      </button>
                    )}
                  </div>
                </div>

                {editingShop && editingShop.id === selectedShop.id ? (
                  <div className="inline-edit-block">
                    <ShopForm
                      initialValues={{
                        name: editingShop.name,
                        description: editingShop.description ?? '',
                        contactPhone: editingShop.contactPhone,
                        contactEmail: editingShop.contactEmail ?? '',
                        rentalTerms: editingShop.rentalTerms ?? '',
                      }}
                      submitLabel="Save shop changes"
                      submittingLabel="Saving..."
                      submitting={savingShop}
                      serverError={shopFormError}
                      serverFieldErrors={shopFieldErrors}
                      onSubmit={handleUpdateShop}
                      onCancel={() => {
                        setEditingShop(null)
                        setShopFormError(null)
                        setShopFieldErrors({})
                      }}
                    />
                  </div>
                ) : (
                  <dl className="account-details shop-details-grid">
                    <div>
                      <dt>Contact phone</dt>
                      <dd>{selectedShop.contactPhone}</dd>
                    </div>
                    {selectedShop.contactEmail && (
                      <div>
                        <dt>Contact email</dt>
                        <dd>{selectedShop.contactEmail}</dd>
                      </div>
                    )}
                    {selectedShop.rentalTerms && (
                      <div className="detail-span-full">
                        <dt>Rental terms &amp; conditions</dt>
                        <dd>{selectedShop.rentalTerms}</dd>
                      </div>
                    )}
                  </dl>
                )}
              </div>

              <div className="account-panel locations-section">
                <div className="shop-detail-head">
                  <div>
                    <h3 className="panel-title">Shop locations &amp; branches</h3>
                    <p className="field-hint">
                      Manage physical pickup branches, operating hours, and optional GPS coordinates.
                    </p>
                  </div>

                  {isShopOwner && selectedShop.status === 'ACTIVE' && !addingLocation && (
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      onClick={() => {
                        setAddingLocation(true)
                        setEditingLocation(null)
                        setLocationFormError(null)
                        setLocationFieldErrors({})
                      }}
                    >
                      Add location
                    </button>
                  )}
                </div>

                {addingLocation && (
                  <div className="inline-edit-block">
                    <ShopLocationForm
                      initialValues={{
                        ...EMPTY_LOCATION_FORM,
                        primaryLocation: locations.every((loc) => loc.status !== 'ACTIVE'),
                      }}
                      submitLabel="Save location"
                      submittingLabel="Adding location..."
                      submitting={savingLocation}
                      serverError={locationFormError}
                      serverFieldErrors={locationFieldErrors}
                      onSubmit={handleAddLocation}
                      onCancel={() => {
                        setAddingLocation(false)
                        setLocationFormError(null)
                        setLocationFieldErrors({})
                      }}
                    />
                  </div>
                )}

                {loadingLocations ? (
                  <p className="loading-state" role="status">
                    Loading shop locations...
                  </p>
                ) : locations.length === 0 ? (
                  <p className="field-hint">No physical locations added for this shop yet.</p>
                ) : (
                  <div className="location-cards">
                    {locations.map((loc) => (
                      <article key={loc.id} className="location-card">
                        {editingLocation && editingLocation.id === loc.id ? (
                          <ShopLocationForm
                            initialValues={{
                              locationName: loc.locationName,
                              addressLine: loc.addressLine,
                              city: loc.city,
                              district: loc.district,
                              latitude: loc.latitude !== null ? String(loc.latitude) : '',
                              longitude: loc.longitude !== null ? String(loc.longitude) : '',
                              contactPhone: loc.contactPhone ?? '',
                              operatingHours: loc.operatingHours,
                              primaryLocation: loc.primaryLocation,
                            }}
                            submitLabel="Save location changes"
                            submittingLabel="Saving..."
                            submitting={savingLocation}
                            serverError={locationFormError}
                            serverFieldErrors={locationFieldErrors}
                            onSubmit={handleUpdateLocation}
                            onCancel={() => {
                              setEditingLocation(null)
                              setLocationFormError(null)
                              setLocationFieldErrors({})
                            }}
                          />
                        ) : (
                          <>
                            <div className="location-card-head">
                              <div className="shop-detail-title-row">
                                <h4 className="location-card-title">{loc.locationName}</h4>
                                {loc.primaryLocation && (
                                  <span className="status-pill status-pill-complete">Primary</span>
                                )}
                                <span
                                  className={`status-pill ${
                                    loc.status === 'ACTIVE'
                                      ? 'status-pill-approved'
                                      : 'status-pill-rejected'
                                  }`}
                                >
                                  {loc.status}
                                </span>
                              </div>

                              {loc.status === 'ACTIVE' && selectedShop.status === 'ACTIVE' && (
                                <div className="shop-detail-actions">
                                  {isShopOwner && (
                                    <button
                                      type="button"
                                      className="btn btn-secondary btn-sm"
                                      onClick={() => {
                                        setEditingLocation(loc)
                                        setAddingLocation(false)
                                        setLocationFormError(null)
                                        setLocationFieldErrors({})
                                      }}
                                    >
                                      Edit
                                    </button>
                                  )}
                                  <button
                                    type="button"
                                    className="btn btn-danger-outline btn-sm"
                                    onClick={() =>
                                      setPendingDeactivation({
                                        kind: 'location',
                                        shopId: selectedShop.id,
                                        location: loc,
                                      })
                                    }
                                  >
                                    Deactivate
                                  </button>
                                </div>
                              )}
                            </div>

                            <p className="location-card-address">
                              {loc.addressLine}, {loc.city}, {loc.district}
                            </p>
                            <div className="location-card-meta">
                              <span>Hours: {loc.operatingHours}</span>
                              {loc.contactPhone && <span>Phone: {loc.contactPhone}</span>}
                              {loc.latitude !== null && loc.longitude !== null && (
                                <span>
                                  GPS: {loc.latitude}, {loc.longitude}
                                </span>
                              )}
                            </div>
                          </>
                        )}
                      </article>
                    ))}
                  </div>
                )}
              </div>
            </div>
          )}
        </div>
      )}

      {pendingDeactivation && (
        <ConfirmDialog
          title={
            pendingDeactivation.kind === 'shop'
              ? `Deactivate "${pendingDeactivation.shop.name}"?`
              : `Deactivate "${pendingDeactivation.location.locationName}"?`
          }
          message={
            pendingDeactivation.kind === 'shop'
              ? 'Deactivating this shop marks it INACTIVE while preserving historical records. You will no longer be able to edit the shop or add locations.'
              : 'Deactivating this branch location marks it INACTIVE while preserving historical records.'
          }
          confirmLabel="Confirm deactivation"
          confirmingLabel="Deactivating..."
          confirming={deactivating}
          onConfirm={() => void handleConfirmDeactivation()}
          onCancel={() => setPendingDeactivation(null)}
        />
      )}
    </section>
  )
}
