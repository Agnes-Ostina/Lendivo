import { useState, type FormEvent } from 'react'
import type { ShopLocationFormValues } from '../types/shop'

interface ShopLocationFormProps {
  initialValues: ShopLocationFormValues
  submitLabel: string
  submittingLabel: string
  submitting: boolean
  serverError: string | null
  serverFieldErrors: Record<string, string>
  onSubmit: (values: ShopLocationFormValues) => Promise<void>
  onCancel?: () => void
}

const PHONE_PATTERN = /^[+0-9][0-9\s\-()]{6,29}$/
const HOURS_RANGE_PATTERN =
  /(24\/7|\d{1,2}:\d{2}\s*(?:AM|PM)?\s*[-–to]+\s*\d{1,2}:\d{2}\s*(?:AM|PM)?)/i

export function ShopLocationForm({
  initialValues,
  submitLabel,
  submittingLabel,
  submitting,
  serverError,
  serverFieldErrors,
  onSubmit,
  onCancel,
}: ShopLocationFormProps) {
  const [values, setValues] = useState<ShopLocationFormValues>(initialValues)
  const [clientErrors, setClientErrors] = useState<Record<string, string>>({})

  const errors: Record<string, string> = {
    ...serverFieldErrors,
    ...clientErrors,
  }

  const updateField = <K extends keyof ShopLocationFormValues>(
    field: K,
    value: ShopLocationFormValues[K],
  ) => {
    setValues((prev) => ({ ...prev, [field]: value }))
    if (clientErrors[field]) {
      setClientErrors((prev) => {
        const next = { ...prev }
        delete next[field]
        return next
      })
    }
  }

  const validate = (): Record<string, string> => {
    const next: Record<string, string> = {}

    if (!values.locationName.trim()) {
      next.locationName = 'Branch or location name is required.'
    } else if (values.locationName.trim().length > 150) {
      next.locationName = 'Location name must not exceed 150 characters.'
    }

    if (!values.addressLine.trim()) {
      next.addressLine = 'Address is required.'
    } else if (values.addressLine.trim().length > 255) {
      next.addressLine = 'Address must not exceed 255 characters.'
    }

    if (!values.city.trim()) {
      next.city = 'City is required.'
    } else if (values.city.trim().length > 100) {
      next.city = 'City must not exceed 100 characters.'
    }

    if (!values.district.trim()) {
      next.district = 'District is required.'
    } else if (values.district.trim().length > 100) {
      next.district = 'District must not exceed 100 characters.'
    }

    const latRaw = values.latitude.trim()
    const lngRaw = values.longitude.trim()
    if ((latRaw.length > 0) !== (lngRaw.length > 0)) {
      const pairError = 'Both latitude and longitude must be provided together.'
      if (!latRaw) {
        next.latitude = pairError
      } else {
        next.longitude = pairError
      }
    } else if (latRaw && lngRaw) {
      const lat = Number(latRaw)
      const lng = Number(lngRaw)
      if (!Number.isFinite(lat) || lat < -90 || lat > 90) {
        next.latitude = 'Latitude must be between -90 and 90.'
      }
      if (!Number.isFinite(lng) || lng < -180 || lng > 180) {
        next.longitude = 'Longitude must be between -180 and 180.'
      }
    }

    const phone = values.contactPhone.trim()
    if (phone && (!PHONE_PATTERN.test(phone) || phone.length > 30)) {
      next.contactPhone = 'Enter a valid phone number (7 to 30 characters).'
    }

    const hours = values.operatingHours.trim()
    if (!hours) {
      next.operatingHours = 'Operating hours are required.'
    } else if (!HOURS_RANGE_PATTERN.test(hours) || hours.length > 255) {
      next.operatingHours =
        'Enter valid operating hours (for example: Mon-Sat 08:30-18:00 or 24/7).'
    }

    return next
  }

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (submitting) {
      return
    }
    const validationErrors = validate()
    if (Object.keys(validationErrors).length > 0) {
      setClientErrors(validationErrors)
      return
    }
    setClientErrors({})
    await onSubmit(values)
  }

  return (
    <form className="auth-form" onSubmit={handleSubmit} noValidate>
      {serverError && (
        <div className="alert alert-error" role="alert">
          {serverError}
        </div>
      )}

      <div className="form-grid">
        <div className="form-field">
          <label className="form-label" htmlFor="location-name">
            Branch / location name
          </label>
          <input
            id="location-name"
            name="locationName"
            type="text"
            className={`form-input${errors.locationName ? ' is-invalid' : ''}`}
            value={values.locationName}
            onChange={(e) => updateField('locationName', e.target.value)}
            placeholder="Main Colombo Branch"
            disabled={submitting}
            aria-invalid={errors.locationName ? 'true' : 'false'}
            aria-describedby={errors.locationName ? 'location-name-error' : undefined}
          />
          {errors.locationName && (
            <p id="location-name-error" className="field-error" role="alert">
              {errors.locationName}
            </p>
          )}
        </div>

        <div className="form-field">
          <label className="form-label" htmlFor="location-phone">
            Branch contact number <span className="label-optional">(optional)</span>
          </label>
          <input
            id="location-phone"
            name="contactPhone"
            type="tel"
            className={`form-input${errors.contactPhone ? ' is-invalid' : ''}`}
            value={values.contactPhone}
            onChange={(e) => updateField('contactPhone', e.target.value)}
            placeholder="+94 11 299 8877"
            disabled={submitting}
            aria-invalid={errors.contactPhone ? 'true' : 'false'}
            aria-describedby={errors.contactPhone ? 'location-phone-error' : undefined}
          />
          {errors.contactPhone && (
            <p id="location-phone-error" className="field-error" role="alert">
              {errors.contactPhone}
            </p>
          )}
        </div>
      </div>

      <div className="form-field">
        <label className="form-label" htmlFor="location-address">
          Address
        </label>
        <input
          id="location-address"
          name="addressLine"
          type="text"
          className={`form-input${errors.addressLine ? ' is-invalid' : ''}`}
          value={values.addressLine}
          onChange={(e) => updateField('addressLine', e.target.value)}
          placeholder="105 Galle Road"
          disabled={submitting}
          aria-invalid={errors.addressLine ? 'true' : 'false'}
          aria-describedby={errors.addressLine ? 'location-address-error' : undefined}
        />
        {errors.addressLine && (
          <p id="location-address-error" className="field-error" role="alert">
            {errors.addressLine}
          </p>
        )}
      </div>

      <div className="form-grid">
        <div className="form-field">
          <label className="form-label" htmlFor="location-city">
            City
          </label>
          <input
            id="location-city"
            name="city"
            type="text"
            className={`form-input${errors.city ? ' is-invalid' : ''}`}
            value={values.city}
            onChange={(e) => updateField('city', e.target.value)}
            placeholder="Colombo"
            disabled={submitting}
            aria-invalid={errors.city ? 'true' : 'false'}
            aria-describedby={errors.city ? 'location-city-error' : undefined}
          />
          {errors.city && (
            <p id="location-city-error" className="field-error" role="alert">
              {errors.city}
            </p>
          )}
        </div>

        <div className="form-field">
          <label className="form-label" htmlFor="location-district">
            District
          </label>
          <input
            id="location-district"
            name="district"
            type="text"
            className={`form-input${errors.district ? ' is-invalid' : ''}`}
            value={values.district}
            onChange={(e) => updateField('district', e.target.value)}
            placeholder="Colombo"
            disabled={submitting}
            aria-invalid={errors.district ? 'true' : 'false'}
            aria-describedby={errors.district ? 'location-district-error' : undefined}
          />
          {errors.district && (
            <p id="location-district-error" className="field-error" role="alert">
              {errors.district}
            </p>
          )}
        </div>
      </div>

      <div className="form-field">
        <label className="form-label" htmlFor="location-hours">
          Operating hours
        </label>
        <input
          id="location-hours"
          name="operatingHours"
          type="text"
          className={`form-input${errors.operatingHours ? ' is-invalid' : ''}`}
          value={values.operatingHours}
          onChange={(e) => updateField('operatingHours', e.target.value)}
          placeholder="Mon-Sat 08:30-18:00"
          disabled={submitting}
          aria-invalid={errors.operatingHours ? 'true' : 'false'}
          aria-describedby={
            errors.operatingHours
              ? 'location-hours-hint location-hours-error'
              : 'location-hours-hint'
          }
        />
        <p id="location-hours-hint" className="field-hint">
          Example: Mon-Sat 08:30-18:00, Daily 9:00 AM - 6:00 PM, or 24/7.
        </p>
        {errors.operatingHours && (
          <p id="location-hours-error" className="field-error" role="alert">
            {errors.operatingHours}
          </p>
        )}
      </div>

      <div className="form-grid">
        <div className="form-field">
          <label className="form-label" htmlFor="location-latitude">
            Latitude <span className="label-optional">(optional)</span>
          </label>
          <input
            id="location-latitude"
            name="latitude"
            type="text"
            inputMode="decimal"
            className={`form-input${errors.latitude ? ' is-invalid' : ''}`}
            value={values.latitude}
            onChange={(e) => updateField('latitude', e.target.value)}
            placeholder="6.927079"
            disabled={submitting}
            aria-invalid={errors.latitude ? 'true' : 'false'}
            aria-describedby={errors.latitude ? 'location-latitude-error' : undefined}
          />
          {errors.latitude && (
            <p id="location-latitude-error" className="field-error" role="alert">
              {errors.latitude}
            </p>
          )}
        </div>

        <div className="form-field">
          <label className="form-label" htmlFor="location-longitude">
            Longitude <span className="label-optional">(optional)</span>
          </label>
          <input
            id="location-longitude"
            name="longitude"
            type="text"
            inputMode="decimal"
            className={`form-input${errors.longitude ? ' is-invalid' : ''}`}
            value={values.longitude}
            onChange={(e) => updateField('longitude', e.target.value)}
            placeholder="79.861244"
            disabled={submitting}
            aria-invalid={errors.longitude ? 'true' : 'false'}
            aria-describedby={errors.longitude ? 'location-longitude-error' : undefined}
          />
          {errors.longitude && (
            <p id="location-longitude-error" className="field-error" role="alert">
              {errors.longitude}
            </p>
          )}
        </div>
      </div>

      <label className="checkbox-row">
        <input
          type="checkbox"
          checked={values.primaryLocation}
          onChange={(e) => updateField('primaryLocation', e.target.checked)}
          disabled={submitting}
        />
        <span>Set as primary branch location</span>
      </label>

      <div className="form-actions">
        <button type="submit" className="btn btn-primary" disabled={submitting}>
          {submitting ? submittingLabel : submitLabel}
        </button>
        {onCancel && (
          <button
            type="button"
            className="btn btn-secondary"
            onClick={onCancel}
            disabled={submitting}
          >
            Cancel
          </button>
        )}
      </div>
    </form>
  )
}
