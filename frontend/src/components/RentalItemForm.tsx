import { useState, type ChangeEvent, type FormEvent } from 'react'
import {
  MAX_IMAGES_PER_ITEM,
  RENTAL_RATE_UNIT_LABELS,
  validateImageFiles,
  type ItemCategory,
  type ItemConditionInput,
  type RentalItem,
  type RentalItemOwnerType,
  type RentalRateUnit,
} from '../types/catalogue'
import type { Shop, ShopLocation } from '../types/shop'

export interface RentalItemFormSubmitValues {
  ownerType: RentalItemOwnerType
  shopId?: string
  shopLocationId?: string
  categoryId: number
  name: string
  description: string
  rentalRate: number
  rentalRateUnit: RentalRateUnit
  refundableDeposit: number
  totalQuantity: number
  condition: ItemConditionInput
  initialFiles: File[]
}

interface RentalItemFormProps {
  mode: 'create' | 'edit'
  defaultOwnerType: RentalItemOwnerType
  allowOwnerTypeSwitch?: boolean
  shops?: Shop[]
  shopLocations?: ShopLocation[]
  onShopChange?: (shopId: string) => void
  categories: ItemCategory[]
  initialValues?: RentalItem
  submitting: boolean
  serverFieldErrors?: Record<string, string>
  submitLabel: string
  onSubmit: (values: RentalItemFormSubmitValues) => void
  onCancel?: () => void
}

const RATE_UNITS: RentalRateUnit[] = ['HOURLY', 'DAILY', 'WEEKLY']

export function RentalItemForm({
  mode,
  defaultOwnerType,
  allowOwnerTypeSwitch = false,
  shops = [],
  shopLocations = [],
  onShopChange,
  categories,
  initialValues,
  submitting,
  serverFieldErrors = {},
  submitLabel,
  onSubmit,
  onCancel,
}: RentalItemFormProps) {
  const activeShops = shops.filter((shop) => shop.status === 'ACTIVE')
  const activeLocations = shopLocations.filter((loc) => loc.status === 'ACTIVE')

  const [ownerType, setOwnerType] = useState<RentalItemOwnerType>(
    initialValues?.ownerType ?? defaultOwnerType,
  )
  const [shopId, setShopId] = useState(
    initialValues?.shopId ?? (defaultOwnerType === 'SHOP' ? activeShops[0]?.id ?? '' : ''),
  )
  const [shopLocationId, setShopLocationId] = useState(initialValues?.shopLocationId ?? '')
  const [categoryId, setCategoryId] = useState(
    initialValues?.categoryId ? String(initialValues.categoryId) : categories[0] ? String(categories[0].id) : '',
  )
  const [name, setName] = useState(initialValues?.name ?? '')
  const [description, setDescription] = useState(initialValues?.description ?? '')
  const [rentalRate, setRentalRate] = useState(
    initialValues ? String(initialValues.rentalRate) : '',
  )
  const [rentalRateUnit, setRentalRateUnit] = useState<RentalRateUnit>(
    initialValues?.rentalRateUnit ?? 'DAILY',
  )
  const [refundableDeposit, setRefundableDeposit] = useState(
    initialValues ? String(initialValues.refundableDeposit) : '0',
  )
  const [totalQuantity, setTotalQuantity] = useState(
    initialValues ? String(initialValues.totalQuantity) : '1',
  )

  const [preExistingDamage, setPreExistingDamage] = useState(
    initialValues?.condition?.preExistingDamage ?? '',
  )
  const [wearAndTear, setWearAndTear] = useState(initialValues?.condition?.wearAndTear ?? '')
  const [missingAccessories, setMissingAccessories] = useState(
    initialValues?.condition?.missingAccessories ?? '',
  )
  const [specialNotes, setSpecialNotes] = useState(initialValues?.condition?.specialNotes ?? '')
  const [initialFiles, setInitialFiles] = useState<File[]>([])
  const [localErrors, setLocalErrors] = useState<Record<string, string>>({})

  const fieldErrors = { ...serverFieldErrors, ...localErrors }

  const handleOwnerTypeChange = (next: RentalItemOwnerType) => {
    setOwnerType(next)
    setLocalErrors((prev) => {
      const copy = { ...prev }
      delete copy.shopId
      return copy
    })
    if (next === 'SHOP') {
      const defaultShop = activeShops[0]?.id ?? ''
      setShopId(defaultShop)
      setShopLocationId('')
      if (defaultShop && onShopChange) {
        onShopChange(defaultShop)
      }
    } else {
      setShopId('')
      setShopLocationId('')
    }
  }

  const handleShopSelect = (nextShopId: string) => {
    setShopId(nextShopId)
    setShopLocationId('')
    if (onShopChange) {
      onShopChange(nextShopId)
    }
  }

  const handleFilesChange = (event: ChangeEvent<HTMLInputElement>) => {
    const selected = event.target.files ? Array.from(event.target.files) : []
    if (selected.length === 0) {
      setInitialFiles([])
      setLocalErrors((prev) => {
        const copy = { ...prev }
        delete copy.files
        return copy
      })
      return
    }
    const validationError = validateImageFiles(selected, 0)
    if (validationError) {
      setInitialFiles([])
      setLocalErrors((prev) => ({ ...prev, files: validationError }))
      return
    }
    setInitialFiles(selected)
    setLocalErrors((prev) => {
      const copy = { ...prev }
      delete copy.files
      return copy
    })
  }

  const validate = (): Record<string, string> => {
    const errors: Record<string, string> = {}

    if (mode === 'create' && ownerType === 'SHOP' && !shopId) {
      errors.shopId = 'Please select an active rental shop.'
    }
    if (!categoryId || Number.isNaN(Number(categoryId))) {
      errors.categoryId = 'Please select an item category.'
    }
    if (!name.trim()) {
      errors.name = 'Item name is required.'
    } else if (name.trim().length > 150) {
      errors.name = 'Item name must not exceed 150 characters.'
    }
    if (!description.trim()) {
      errors.description = 'Description is required.'
    } else if (description.trim().length > 3000) {
      errors.description = 'Description must not exceed 3000 characters.'
    }

    const parsedRate = Number(rentalRate)
    if (rentalRate.trim() === '' || Number.isNaN(parsedRate) || parsedRate <= 0) {
      errors.rentalRate = 'Rental rate must be greater than zero.'
    }

    const parsedDeposit = Number(refundableDeposit)
    if (refundableDeposit.trim() === '' || Number.isNaN(parsedDeposit) || parsedDeposit < 0) {
      errors.refundableDeposit = 'Refundable deposit cannot be negative.'
    }

    const parsedQty = Number(totalQuantity)
    if (
      totalQuantity.trim() === '' ||
      !Number.isInteger(parsedQty) ||
      parsedQty < 1
    ) {
      errors.totalQuantity = 'Total quantity must be a whole number of at least 1.'
    }

    if (mode === 'create' && initialFiles.length > 0) {
      const fileError = validateImageFiles(initialFiles, 0)
      if (fileError) {
        errors.files = fileError
      }
    }

    return errors
  }

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    const errors = validate()
    setLocalErrors(errors)
    if (Object.keys(errors).length > 0) {
      return
    }

    onSubmit({
      ownerType,
      shopId: ownerType === 'SHOP' ? shopId : undefined,
      shopLocationId: ownerType === 'SHOP' && shopLocationId ? shopLocationId : undefined,
      categoryId: Number(categoryId),
      name: name.trim(),
      description: description.trim(),
      rentalRate: Number(rentalRate),
      rentalRateUnit,
      refundableDeposit: Number(refundableDeposit),
      totalQuantity: Number(totalQuantity),
      condition: {
        preExistingDamage: preExistingDamage.trim() || undefined,
        wearAndTear: wearAndTear.trim() || undefined,
        missingAccessories: missingAccessories.trim() || undefined,
        specialNotes: specialNotes.trim() || undefined,
      },
      initialFiles,
    })
  }

  return (
    <form className="auth-form" onSubmit={handleSubmit} noValidate>
      {mode === 'create' && allowOwnerTypeSwitch && (
        <div className="field-group">
          <label className="field-label" htmlFor="item-owner-type">
            Listing ownership
          </label>
          <select
            id="item-owner-type"
            className="field-input"
            value={ownerType}
            onChange={(e) => handleOwnerTypeChange(e.target.value as RentalItemOwnerType)}
            disabled={submitting}
          >
            <option value="SHOP">Rental Shop</option>
            <option value="INDIVIDUAL_LENDER">Individual Lender</option>
          </select>
        </div>
      )}

      {ownerType === 'SHOP' && (
        <div className="form-grid">
          {mode === 'create' ? (
            <div className="field-group">
              <label className="field-label" htmlFor="item-shop">
                Rental shop
              </label>
              <select
                id="item-shop"
                className={`field-input${fieldErrors.shopId ? ' field-input-error' : ''}`}
                value={shopId}
                onChange={(e) => handleShopSelect(e.target.value)}
                disabled={submitting || activeShops.length === 0}
              >
                <option value="">
                  {activeShops.length === 0 ? 'No active shops available' : 'Select a rental shop'}
                </option>
                {activeShops.map((shop) => (
                  <option key={shop.id} value={shop.id}>
                    {shop.name}
                  </option>
                ))}
              </select>
              {fieldErrors.shopId && <p className="field-error">{fieldErrors.shopId}</p>}
            </div>
          ) : (
            <div className="field-group">
              <label className="field-label" htmlFor="item-shop-readonly">
                Rental shop
              </label>
              <input
                id="item-shop-readonly"
                type="text"
                className="field-input"
                value={initialValues?.shopName ?? 'Rental shop'}
                disabled
              />
            </div>
          )}

          <div className="field-group">
            <label className="field-label" htmlFor="item-shop-location">
              Branch location <span className="field-optional">(optional)</span>
            </label>
            <select
              id="item-shop-location"
              className={`field-input${fieldErrors.shopLocationId ? ' field-input-error' : ''}`}
              value={shopLocationId}
              onChange={(e) => setShopLocationId(e.target.value)}
              disabled={submitting || activeLocations.length === 0}
            >
              <option value="">
                {activeLocations.length === 0 ? 'No active branches' : 'Shop default / all branches'}
              </option>
              {activeLocations.map((loc) => (
                <option key={loc.id} value={loc.id}>
                  {loc.locationName} ({loc.city})
                </option>
              ))}
            </select>
            {fieldErrors.shopLocationId && (
              <p className="field-error">{fieldErrors.shopLocationId}</p>
            )}
          </div>
        </div>
      )}

      <div className="form-grid">
        <div className="field-group">
          <label className="field-label" htmlFor="item-name">
            Item name
          </label>
          <input
            id="item-name"
            type="text"
            className={`field-input${fieldErrors.name ? ' field-input-error' : ''}`}
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="e.g. Sony A7 IV Mirrorless Camera"
            disabled={submitting}
          />
          {fieldErrors.name && <p className="field-error">{fieldErrors.name}</p>}
        </div>

        <div className="field-group">
          <label className="field-label" htmlFor="item-category">
            Category
          </label>
          <select
            id="item-category"
            className={`field-input${fieldErrors.categoryId ? ' field-input-error' : ''}`}
            value={categoryId}
            onChange={(e) => setCategoryId(e.target.value)}
            disabled={submitting || categories.length === 0}
          >
            <option value="">Select a category</option>
            {categories.map((cat) => (
              <option key={cat.id} value={String(cat.id)}>
                {cat.name}
              </option>
            ))}
          </select>
          {fieldErrors.categoryId && <p className="field-error">{fieldErrors.categoryId}</p>}
        </div>
      </div>

      <div className="field-group">
        <label className="field-label" htmlFor="item-description">
          Description
        </label>
        <textarea
          id="item-description"
          className={`field-input field-textarea${fieldErrors.description ? ' field-input-error' : ''}`}
          value={description}
          onChange={(e) => setDescription(e.target.value)}
          placeholder="Describe included accessories, specifications, and intended use."
          rows={3}
          disabled={submitting}
        />
        {fieldErrors.description && <p className="field-error">{fieldErrors.description}</p>}
      </div>

      <div className="form-grid-four">
        <div className="field-group">
          <label className="field-label" htmlFor="item-rental-rate">
            Rental rate (LKR)
          </label>
          <input
            id="item-rental-rate"
            type="number"
            min="0.01"
            step="0.01"
            className={`field-input${fieldErrors.rentalRate ? ' field-input-error' : ''}`}
            value={rentalRate}
            onChange={(e) => setRentalRate(e.target.value)}
            placeholder="e.g. 4500"
            disabled={submitting}
          />
          {fieldErrors.rentalRate && <p className="field-error">{fieldErrors.rentalRate}</p>}
        </div>

        <div className="field-group">
          <label className="field-label" htmlFor="item-rate-unit">
            Rate unit
          </label>
          <select
            id="item-rate-unit"
            className={`field-input${fieldErrors.rentalRateUnit ? ' field-input-error' : ''}`}
            value={rentalRateUnit}
            onChange={(e) => setRentalRateUnit(e.target.value as RentalRateUnit)}
            disabled={submitting}
          >
            {RATE_UNITS.map((unit) => (
              <option key={unit} value={unit}>
                {RENTAL_RATE_UNIT_LABELS[unit]}
              </option>
            ))}
          </select>
          {fieldErrors.rentalRateUnit && (
            <p className="field-error">{fieldErrors.rentalRateUnit}</p>
          )}
        </div>

        <div className="field-group">
          <label className="field-label" htmlFor="item-deposit">
            Refundable deposit (LKR)
          </label>
          <input
            id="item-deposit"
            type="number"
            min="0"
            step="0.01"
            className={`field-input${fieldErrors.refundableDeposit ? ' field-input-error' : ''}`}
            value={refundableDeposit}
            onChange={(e) => setRefundableDeposit(e.target.value)}
            placeholder="0"
            disabled={submitting}
          />
          {fieldErrors.refundableDeposit && (
            <p className="field-error">{fieldErrors.refundableDeposit}</p>
          )}
        </div>

        <div className="field-group">
          <label className="field-label" htmlFor="item-quantity">
            Total quantity
          </label>
          <input
            id="item-quantity"
            type="number"
            min="1"
            step="1"
            className={`field-input${fieldErrors.totalQuantity ? ' field-input-error' : ''}`}
            value={totalQuantity}
            onChange={(e) => setTotalQuantity(e.target.value)}
            disabled={submitting}
          />
          {fieldErrors.totalQuantity && (
            <p className="field-error">{fieldErrors.totalQuantity}</p>
          )}
        </div>
      </div>

      <fieldset className="condition-fieldset">
        <legend className="condition-legend">Pre-rental item condition (optional)</legend>
        <div className="form-grid">
          <div className="field-group">
            <label className="field-label" htmlFor="item-damage">
              Pre-existing damage
            </label>
            <input
              id="item-damage"
              type="text"
              className="field-input"
              value={preExistingDamage}
              onChange={(e) => setPreExistingDamage(e.target.value)}
              placeholder="e.g. Small scratch on side casing"
              disabled={submitting}
            />
          </div>

          <div className="field-group">
            <label className="field-label" htmlFor="item-wear">
              Wear and tear
            </label>
            <input
              id="item-wear"
              type="text"
              className="field-input"
              value={wearAndTear}
              onChange={(e) => setWearAndTear(e.target.value)}
              placeholder="e.g. Light grip wear"
              disabled={submitting}
            />
          </div>

          <div className="field-group">
            <label className="field-label" htmlFor="item-missing">
              Missing accessories
            </label>
            <input
              id="item-missing"
              type="text"
              className="field-input"
              value={missingAccessories}
              onChange={(e) => setMissingAccessories(e.target.value)}
              placeholder="e.g. No carry strap"
              disabled={submitting}
            />
          </div>

          <div className="field-group">
            <label className="field-label" htmlFor="item-special-notes">
              Special condition notes
            </label>
            <input
              id="item-special-notes"
              type="text"
              className="field-input"
              value={specialNotes}
              onChange={(e) => setSpecialNotes(e.target.value)}
              placeholder="e.g. Keep lens cap attached during transport"
              disabled={submitting}
            />
          </div>
        </div>
      </fieldset>

      {mode === 'create' && (
        <div className="field-group">
          <label className="field-label" htmlFor="item-initial-images">
            Item photos <span className="field-optional">(optional, JPEG/PNG/WebP up to 5 MB each, max {MAX_IMAGES_PER_ITEM})</span>
          </label>
          <input
            id="item-initial-images"
            type="file"
            accept="image/jpeg,image/png,image/webp"
            multiple
            className="field-input"
            onChange={handleFilesChange}
            disabled={submitting}
          />
          {initialFiles.length > 0 && (
            <p className="field-hint">
              {initialFiles.length} image{initialFiles.length === 1 ? '' : 's'} selected:{' '}
              {initialFiles.map((file) => file.name).join(', ')}
            </p>
          )}
          {fieldErrors.files && <p className="field-error">{fieldErrors.files}</p>}
        </div>
      )}

      <div className="panel-actions">
        <button type="submit" className="btn btn-primary" disabled={submitting}>
          {submitting ? 'Saving...' : submitLabel}
        </button>
        {onCancel && (
          <button type="button" className="btn btn-secondary" onClick={onCancel} disabled={submitting}>
            Cancel
          </button>
        )}
      </div>
    </form>
  )
}
