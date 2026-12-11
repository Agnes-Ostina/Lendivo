import { useState, type FormEvent } from 'react'
import type { ShopFormValues } from '../types/shop'

interface ShopFormProps {
  initialValues: ShopFormValues
  submitLabel: string
  submittingLabel: string
  submitting: boolean
  serverError: string | null
  serverFieldErrors: Record<string, string>
  onSubmit: (values: ShopFormValues) => Promise<void>
  onCancel?: () => void
}

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
const PHONE_PATTERN = /^[+0-9][0-9\s\-()]{6,29}$/

export function ShopForm({
  initialValues,
  submitLabel,
  submittingLabel,
  submitting,
  serverError,
  serverFieldErrors,
  onSubmit,
  onCancel,
}: ShopFormProps) {
  const [values, setValues] = useState<ShopFormValues>(initialValues)
  const [clientErrors, setClientErrors] = useState<Record<string, string>>({})

  const errors: Record<string, string> = {
    ...serverFieldErrors,
    ...clientErrors,
  }

  const updateField = (field: keyof ShopFormValues, value: string) => {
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
    const name = values.name.trim()
    const phone = values.contactPhone.trim()
    const email = values.contactEmail.trim()

    if (!name) {
      next.name = 'Shop name is required.'
    } else if (name.length > 150) {
      next.name = 'Shop name must not exceed 150 characters.'
    }

    if (!phone) {
      next.contactPhone = 'Contact phone number is required.'
    } else if (!PHONE_PATTERN.test(phone) || phone.length > 30) {
      next.contactPhone = 'Enter a valid phone number (7 to 30 characters).'
    }

    if (email && (!EMAIL_PATTERN.test(email) || email.length > 255)) {
      next.contactEmail = 'Enter a valid email address.'
    }

    if (values.description.trim().length > 2000) {
      next.description = 'Description must not exceed 2000 characters.'
    }

    if (values.rentalTerms.trim().length > 4000) {
      next.rentalTerms = 'Rental terms must not exceed 4000 characters.'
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

      <div className="form-field">
        <label className="form-label" htmlFor="shop-name">
          Shop name
        </label>
        <input
          id="shop-name"
          name="name"
          type="text"
          className={`form-input${errors.name ? ' is-invalid' : ''}`}
          value={values.name}
          onChange={(e) => updateField('name', e.target.value)}
          placeholder="Colombo Gear Hub"
          disabled={submitting}
          aria-invalid={errors.name ? 'true' : 'false'}
          aria-describedby={errors.name ? 'shop-name-error' : undefined}
        />
        {errors.name && (
          <p id="shop-name-error" className="field-error" role="alert">
            {errors.name}
          </p>
        )}
      </div>

      <div className="form-grid">
        <div className="form-field">
          <label className="form-label" htmlFor="shop-phone">
            Contact number
          </label>
          <input
            id="shop-phone"
            name="contactPhone"
            type="tel"
            className={`form-input${errors.contactPhone ? ' is-invalid' : ''}`}
            value={values.contactPhone}
            onChange={(e) => updateField('contactPhone', e.target.value)}
            placeholder="+94 11 234 5678"
            disabled={submitting}
            aria-invalid={errors.contactPhone ? 'true' : 'false'}
            aria-describedby={errors.contactPhone ? 'shop-phone-error' : undefined}
          />
          {errors.contactPhone && (
            <p id="shop-phone-error" className="field-error" role="alert">
              {errors.contactPhone}
            </p>
          )}
        </div>

        <div className="form-field">
          <label className="form-label" htmlFor="shop-email">
            Contact email <span className="label-optional">(optional)</span>
          </label>
          <input
            id="shop-email"
            name="contactEmail"
            type="email"
            className={`form-input${errors.contactEmail ? ' is-invalid' : ''}`}
            value={values.contactEmail}
            onChange={(e) => updateField('contactEmail', e.target.value)}
            placeholder="shop@example.com"
            disabled={submitting}
            aria-invalid={errors.contactEmail ? 'true' : 'false'}
            aria-describedby={errors.contactEmail ? 'shop-email-error' : undefined}
          />
          {errors.contactEmail && (
            <p id="shop-email-error" className="field-error" role="alert">
              {errors.contactEmail}
            </p>
          )}
        </div>
      </div>

      <div className="form-field">
        <label className="form-label" htmlFor="shop-description">
          Shop description <span className="label-optional">(optional)</span>
        </label>
        <textarea
          id="shop-description"
          name="description"
          rows={3}
          className={`form-input form-textarea${errors.description ? ' is-invalid' : ''}`}
          value={values.description}
          onChange={(e) => updateField('description', e.target.value)}
          placeholder="Describe the types of rental equipment and services your shop provides."
          disabled={submitting}
          aria-invalid={errors.description ? 'true' : 'false'}
          aria-describedby={errors.description ? 'shop-description-error' : undefined}
        />
        {errors.description && (
          <p id="shop-description-error" className="field-error" role="alert">
            {errors.description}
          </p>
        )}
      </div>

      <div className="form-field">
        <label className="form-label" htmlFor="shop-terms">
          Rental terms and conditions <span className="label-optional">(optional)</span>
        </label>
        <textarea
          id="shop-terms"
          name="rentalTerms"
          rows={3}
          className={`form-input form-textarea${errors.rentalTerms ? ' is-invalid' : ''}`}
          value={values.rentalTerms}
          onChange={(e) => updateField('rentalTerms', e.target.value)}
          placeholder="Specify ID requirements, deposit policies, pickup windows, or late return terms."
          disabled={submitting}
          aria-invalid={errors.rentalTerms ? 'true' : 'false'}
          aria-describedby={errors.rentalTerms ? 'shop-terms-error' : undefined}
        />
        {errors.rentalTerms && (
          <p id="shop-terms-error" className="field-error" role="alert">
            {errors.rentalTerms}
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
