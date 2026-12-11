import { useState, type FormEvent } from 'react'
import { ROLE_METADATA } from '../types/auth'
import type { ProviderFormValues, ProviderType } from '../types/provider'

interface ProviderProfileFormProps {
  providerType: ProviderType
  initialValues: ProviderFormValues
  submitLabel: string
  submittingLabel: string
  submitting: boolean
  serverError: string | null
  serverFieldErrors: Record<string, string>
  onSubmit: (values: ProviderFormValues) => Promise<void>
  onCancel?: () => void
}

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
const PHONE_PATTERN = /^[+0-9][0-9\s\-()]{6,29}$/
const POSTAL_CODE_PATTERN = /^[A-Za-z0-9\-\s]{3,20}$/
const SRI_LANKAN_NIC_PATTERN = /^(?:[0-9]{9}[VvXx]|[0-9]{12})$/

export function ProviderProfileForm({
  providerType,
  initialValues,
  submitLabel,
  submittingLabel,
  submitting,
  serverError,
  serverFieldErrors,
  onSubmit,
  onCancel,
}: ProviderProfileFormProps) {
  const [values, setValues] = useState<ProviderFormValues>(initialValues)
  const [clientErrors, setClientErrors] = useState<Record<string, string>>({})

  const isShopOwner = providerType === 'SHOP_OWNER'
  const isIndividualLender = providerType === 'INDIVIDUAL_LENDER'

  const mergedErrors: Record<string, string> = {
    ...serverFieldErrors,
    ...clientErrors,
  }

  const updateField = (field: keyof ProviderFormValues, value: string) => {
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
    const errors: Record<string, string> = {}

    const displayName = values.displayName.trim()
    const contactPerson = values.contactPersonName.trim()
    const email = values.contactEmail.trim()
    const phone = values.contactPhone.trim()
    const address = values.addressLine.trim()
    const city = values.city.trim()
    const district = values.district.trim()
    const postalCode = values.postalCode.trim()
    const description = values.description.trim()
    const nic = values.nicNumber.trim()

    if (!displayName) {
      errors.displayName = isShopOwner
        ? 'Shop or business name is required.'
        : 'Display name is required.'
    } else if (displayName.length > 150) {
      errors.displayName = 'Display name must not exceed 150 characters.'
    }

    if (isShopOwner && !contactPerson) {
      errors.contactPersonName = 'Contact person name is required for shop owners.'
    } else if (contactPerson.length > 150) {
      errors.contactPersonName = 'Contact person name must not exceed 150 characters.'
    }

    if (!email) {
      errors.contactEmail = 'Contact email is required.'
    } else if (!EMAIL_PATTERN.test(email)) {
      errors.contactEmail = 'Enter a valid email address.'
    } else if (email.length > 255) {
      errors.contactEmail = 'Contact email must not exceed 255 characters.'
    }

    if (!phone) {
      errors.contactPhone = 'Contact phone number is required.'
    } else if (!PHONE_PATTERN.test(phone) || phone.length > 30) {
      errors.contactPhone = 'Enter a valid phone number (7 to 30 characters).'
    }

    if (!address) {
      errors.addressLine = 'Address is required.'
    } else if (address.length > 255) {
      errors.addressLine = 'Address must not exceed 255 characters.'
    }

    if (!city) {
      errors.city = 'City is required.'
    } else if (city.length > 100) {
      errors.city = 'City must not exceed 100 characters.'
    }

    if (!district) {
      errors.district = 'District is required.'
    } else if (district.length > 100) {
      errors.district = 'District must not exceed 100 characters.'
    }

    if (postalCode && (!POSTAL_CODE_PATTERN.test(postalCode) || postalCode.length > 20)) {
      errors.postalCode = 'Postal code must contain 3 to 20 letters, numbers, spaces, or hyphens.'
    }

    if (description.length > 1000) {
      errors.description = 'Description must not exceed 1000 characters.'
    }

    if (isIndividualLender) {
      if (!nic) {
        errors.nicNumber = 'NIC number is required for individual lender onboarding.'
      } else if (!SRI_LANKAN_NIC_PATTERN.test(nic)) {
        errors.nicNumber =
          'Enter a valid Sri Lankan NIC format (9 digits followed by V/X, or 12 digits).'
      }
    }

    return errors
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

      <div className="readonly-pill-row">
        <span className="readonly-label">Provider role</span>
        <span className="role-badge">{ROLE_METADATA[providerType].label}</span>
      </div>

      <div className="form-grid">
        <div className="form-field">
          <label className="form-label" htmlFor="provider-display-name">
            {isShopOwner ? 'Shop / business name' : 'Display name'}
          </label>
          <input
            id="provider-display-name"
            name="displayName"
            type="text"
            className={`form-input${mergedErrors.displayName ? ' is-invalid' : ''}`}
            value={values.displayName}
            onChange={(e) => updateField('displayName', e.target.value)}
            placeholder={isShopOwner ? 'Colombo Gear Rentals' : 'Your public provider name'}
            disabled={submitting}
            aria-invalid={mergedErrors.displayName ? 'true' : 'false'}
            aria-describedby={mergedErrors.displayName ? 'provider-display-name-error' : undefined}
          />
          {mergedErrors.displayName && (
            <p id="provider-display-name-error" className="field-error" role="alert">
              {mergedErrors.displayName}
            </p>
          )}
        </div>

        <div className="form-field">
          <label className="form-label" htmlFor="provider-contact-person">
            Contact person name{' '}
            {!isShopOwner && <span className="label-optional">(optional)</span>}
          </label>
          <input
            id="provider-contact-person"
            name="contactPersonName"
            type="text"
            className={`form-input${mergedErrors.contactPersonName ? ' is-invalid' : ''}`}
            value={values.contactPersonName}
            onChange={(e) => updateField('contactPersonName', e.target.value)}
            placeholder="Primary contact person"
            disabled={submitting}
            aria-invalid={mergedErrors.contactPersonName ? 'true' : 'false'}
            aria-describedby={
              mergedErrors.contactPersonName ? 'provider-contact-person-error' : undefined
            }
          />
          {mergedErrors.contactPersonName && (
            <p id="provider-contact-person-error" className="field-error" role="alert">
              {mergedErrors.contactPersonName}
            </p>
          )}
        </div>

        <div className="form-field">
          <label className="form-label" htmlFor="provider-contact-email">
            Contact email
          </label>
          <input
            id="provider-contact-email"
            name="contactEmail"
            type="email"
            className={`form-input${mergedErrors.contactEmail ? ' is-invalid' : ''}`}
            value={values.contactEmail}
            onChange={(e) => updateField('contactEmail', e.target.value)}
            placeholder="contact@example.com"
            disabled={submitting}
            aria-invalid={mergedErrors.contactEmail ? 'true' : 'false'}
            aria-describedby={
              mergedErrors.contactEmail ? 'provider-contact-email-error' : undefined
            }
          />
          {mergedErrors.contactEmail && (
            <p id="provider-contact-email-error" className="field-error" role="alert">
              {mergedErrors.contactEmail}
            </p>
          )}
        </div>

        <div className="form-field">
          <label className="form-label" htmlFor="provider-contact-phone">
            Contact phone
          </label>
          <input
            id="provider-contact-phone"
            name="contactPhone"
            type="tel"
            className={`form-input${mergedErrors.contactPhone ? ' is-invalid' : ''}`}
            value={values.contactPhone}
            onChange={(e) => updateField('contactPhone', e.target.value)}
            placeholder="+94 77 123 4567"
            disabled={submitting}
            aria-invalid={mergedErrors.contactPhone ? 'true' : 'false'}
            aria-describedby={
              mergedErrors.contactPhone ? 'provider-contact-phone-error' : undefined
            }
          />
          {mergedErrors.contactPhone && (
            <p id="provider-contact-phone-error" className="field-error" role="alert">
              {mergedErrors.contactPhone}
            </p>
          )}
        </div>
      </div>

      <div className="form-field">
        <label className="form-label" htmlFor="provider-address">
          Address
        </label>
        <input
          id="provider-address"
          name="addressLine"
          type="text"
          className={`form-input${mergedErrors.addressLine ? ' is-invalid' : ''}`}
          value={values.addressLine}
          onChange={(e) => updateField('addressLine', e.target.value)}
          placeholder="Street address or shop location"
          disabled={submitting}
          aria-invalid={mergedErrors.addressLine ? 'true' : 'false'}
          aria-describedby={mergedErrors.addressLine ? 'provider-address-error' : undefined}
        />
        {mergedErrors.addressLine && (
          <p id="provider-address-error" className="field-error" role="alert">
            {mergedErrors.addressLine}
          </p>
        )}
      </div>

      <div className="form-grid form-grid-three">
        <div className="form-field">
          <label className="form-label" htmlFor="provider-city">
            City
          </label>
          <input
            id="provider-city"
            name="city"
            type="text"
            className={`form-input${mergedErrors.city ? ' is-invalid' : ''}`}
            value={values.city}
            onChange={(e) => updateField('city', e.target.value)}
            placeholder="Colombo"
            disabled={submitting}
            aria-invalid={mergedErrors.city ? 'true' : 'false'}
            aria-describedby={mergedErrors.city ? 'provider-city-error' : undefined}
          />
          {mergedErrors.city && (
            <p id="provider-city-error" className="field-error" role="alert">
              {mergedErrors.city}
            </p>
          )}
        </div>

        <div className="form-field">
          <label className="form-label" htmlFor="provider-district">
            District
          </label>
          <input
            id="provider-district"
            name="district"
            type="text"
            className={`form-input${mergedErrors.district ? ' is-invalid' : ''}`}
            value={values.district}
            onChange={(e) => updateField('district', e.target.value)}
            placeholder="Colombo"
            disabled={submitting}
            aria-invalid={mergedErrors.district ? 'true' : 'false'}
            aria-describedby={mergedErrors.district ? 'provider-district-error' : undefined}
          />
          {mergedErrors.district && (
            <p id="provider-district-error" className="field-error" role="alert">
              {mergedErrors.district}
            </p>
          )}
        </div>

        <div className="form-field">
          <label className="form-label" htmlFor="provider-postal-code">
            Postal code <span className="label-optional">(optional)</span>
          </label>
          <input
            id="provider-postal-code"
            name="postalCode"
            type="text"
            className={`form-input${mergedErrors.postalCode ? ' is-invalid' : ''}`}
            value={values.postalCode}
            onChange={(e) => updateField('postalCode', e.target.value)}
            placeholder="00100"
            disabled={submitting}
            aria-invalid={mergedErrors.postalCode ? 'true' : 'false'}
            aria-describedby={mergedErrors.postalCode ? 'provider-postal-code-error' : undefined}
          />
          {mergedErrors.postalCode && (
            <p id="provider-postal-code-error" className="field-error" role="alert">
              {mergedErrors.postalCode}
            </p>
          )}
        </div>
      </div>

      {isIndividualLender && (
        <div className="form-field">
          <label className="form-label" htmlFor="provider-nic-number">
            NIC number
          </label>
          <input
            id="provider-nic-number"
            name="nicNumber"
            type="text"
            className={`form-input${mergedErrors.nicNumber ? ' is-invalid' : ''}`}
            value={values.nicNumber}
            onChange={(e) => updateField('nicNumber', e.target.value)}
            placeholder="199812345678 or 981234567V"
            disabled={submitting}
            aria-invalid={mergedErrors.nicNumber ? 'true' : 'false'}
            aria-describedby={
              mergedErrors.nicNumber
                ? 'provider-nic-hint provider-nic-error'
                : 'provider-nic-hint'
            }
          />
          <p id="provider-nic-hint" className="field-hint">
            Checked for Sri Lankan NIC format and manual administrator review only; this is not
            government identity verification.
          </p>
          {mergedErrors.nicNumber && (
            <p id="provider-nic-error" className="field-error" role="alert">
              {mergedErrors.nicNumber}
            </p>
          )}
        </div>
      )}

      <div className="form-field">
        <label className="form-label" htmlFor="provider-description">
          Short description <span className="label-optional">(optional)</span>
        </label>
        <textarea
          id="provider-description"
          name="description"
          rows={3}
          className={`form-input form-textarea${mergedErrors.description ? ' is-invalid' : ''}`}
          value={values.description}
          onChange={(e) => updateField('description', e.target.value)}
          placeholder="Briefly describe your rental shop, items, or relocation needs."
          disabled={submitting}
          aria-invalid={mergedErrors.description ? 'true' : 'false'}
          aria-describedby={mergedErrors.description ? 'provider-description-error' : undefined}
        />
        {mergedErrors.description && (
          <p id="provider-description-error" className="field-error" role="alert">
            {mergedErrors.description}
          </p>
        )}
      </div>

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
