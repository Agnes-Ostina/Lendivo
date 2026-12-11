import { useState, type FormEvent } from 'react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { PasswordField } from '../components/PasswordField'
import { useAuth } from '../context/useAuth'
import {
  ApiError,
  getDefaultRouteForRoles,
  PUBLIC_REGISTRATION_ROLES,
  type PublicRoleCode,
} from '../types/auth'

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

export function RegisterPage() {
  const { isAuthenticated, user, register } = useAuth()
  const navigate = useNavigate()

  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [phoneNumber, setPhoneNumber] = useState('')
  const [role, setRole] = useState<PublicRoleCode>('CUSTOMER')
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  if (isAuthenticated && user) {
    return <Navigate to={getDefaultRouteForRoles(user.roles)} replace />
  }

  const validate = (): Record<string, string> => {
    const errors: Record<string, string> = {}
    const trimmedName = fullName.trim()
    const trimmedEmail = email.trim()
    const trimmedPhone = phoneNumber.trim()

    if (!trimmedName) {
      errors.fullName = 'Full name is required.'
    } else if (trimmedName.length > 150) {
      errors.fullName = 'Full name must not exceed 150 characters.'
    }

    if (!trimmedEmail) {
      errors.email = 'Email address is required.'
    } else if (!EMAIL_PATTERN.test(trimmedEmail)) {
      errors.email = 'Enter a valid email address.'
    } else if (trimmedEmail.length > 255) {
      errors.email = 'Email address must not exceed 255 characters.'
    }

    if (!password) {
      errors.password = 'Password is required.'
    } else if (password.length < 8 || password.length > 72) {
      errors.password = 'Password must be between 8 and 72 characters.'
    }

    if (trimmedPhone.length > 30) {
      errors.phoneNumber = 'Phone number must not exceed 30 characters.'
    }

    return errors
  }

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    setFormError(null)

    const validationErrors = validate()
    if (Object.keys(validationErrors).length > 0) {
      setFieldErrors(validationErrors)
      return
    }

    setFieldErrors({})
    setSubmitting(true)
    try {
      const created = await register({
        fullName: fullName.trim(),
        email: email.trim(),
        password,
        phoneNumber: phoneNumber.trim() || undefined,
        role,
      })

      navigate('/login', {
        replace: true,
        state: {
          registeredEmail: created.email,
          registrationSuccess: true,
        },
      })
    } catch (error) {
      if (error instanceof ApiError) {
        setFormError(error.message)
        if (Object.keys(error.fieldErrors).length > 0) {
          setFieldErrors(error.fieldErrors)
        }
      } else {
        setFormError('Unable to create your account right now. Please try again.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <section className="auth-card auth-card-wide" aria-labelledby="register-heading">
      <div className="auth-header">
        <p className="eyebrow">GET STARTED</p>
        <h1 id="register-heading" className="auth-title">
          Create your Lendivo account
        </h1>
        <p className="auth-subtitle">
          Choose the account role that best matches how you plan to use Lendivo.
        </p>
      </div>

      {formError && (
        <div className="alert alert-error" role="alert">
          {formError}
        </div>
      )}

      <form className="auth-form" onSubmit={handleSubmit} noValidate>
        <div className="form-field">
          <label className="form-label" htmlFor="register-full-name">
            Full name
          </label>
          <input
            id="register-full-name"
            name="fullName"
            type="text"
            className={`form-input${fieldErrors.fullName ? ' is-invalid' : ''}`}
            value={fullName}
            onChange={(event) => {
              setFullName(event.target.value)
              if (fieldErrors.fullName) {
                setFieldErrors((prev) => ({ ...prev, fullName: '' }))
              }
            }}
            autoComplete="name"
            placeholder="Amaya Perera"
            disabled={submitting}
            aria-invalid={fieldErrors.fullName ? 'true' : 'false'}
            aria-describedby={fieldErrors.fullName ? 'register-full-name-error' : undefined}
          />
          {fieldErrors.fullName && (
            <p id="register-full-name-error" className="field-error" role="alert">
              {fieldErrors.fullName}
            </p>
          )}
        </div>

        <div className="form-field">
          <label className="form-label" htmlFor="register-email">
            Email address
          </label>
          <input
            id="register-email"
            name="email"
            type="email"
            className={`form-input${fieldErrors.email ? ' is-invalid' : ''}`}
            value={email}
            onChange={(event) => {
              setEmail(event.target.value)
              if (fieldErrors.email) {
                setFieldErrors((prev) => ({ ...prev, email: '' }))
              }
            }}
            autoComplete="email"
            placeholder="you@example.com"
            disabled={submitting}
            aria-invalid={fieldErrors.email ? 'true' : 'false'}
            aria-describedby={fieldErrors.email ? 'register-email-error' : undefined}
          />
          {fieldErrors.email && (
            <p id="register-email-error" className="field-error" role="alert">
              {fieldErrors.email}
            </p>
          )}
        </div>

        <PasswordField
          id="register-password"
          name="password"
          label="Password"
          value={password}
          onChange={(val) => {
            setPassword(val)
            if (fieldErrors.password) {
              setFieldErrors((prev) => ({ ...prev, password: '' }))
            }
          }}
          autoComplete="new-password"
          placeholder="Create a strong password"
          hint="Use 8 to 72 characters."
          error={fieldErrors.password}
          disabled={submitting}
        />

        <div className="form-field">
          <label className="form-label" htmlFor="register-phone">
            Phone number <span className="label-optional">(optional)</span>
          </label>
          <input
            id="register-phone"
            name="phoneNumber"
            type="tel"
            className={`form-input${fieldErrors.phoneNumber ? ' is-invalid' : ''}`}
            value={phoneNumber}
            onChange={(event) => {
              setPhoneNumber(event.target.value)
              if (fieldErrors.phoneNumber) {
                setFieldErrors((prev) => ({ ...prev, phoneNumber: '' }))
              }
            }}
            autoComplete="tel"
            placeholder="+94 77 123 4567"
            disabled={submitting}
            aria-invalid={fieldErrors.phoneNumber ? 'true' : 'false'}
            aria-describedby={fieldErrors.phoneNumber ? 'register-phone-error' : undefined}
          />
          {fieldErrors.phoneNumber && (
            <p id="register-phone-error" className="field-error" role="alert">
              {fieldErrors.phoneNumber}
            </p>
          )}
        </div>

        <fieldset className="form-fieldset" disabled={submitting}>
          <legend className="form-label">Account role</legend>
          <div className="role-option-grid">
            {PUBLIC_REGISTRATION_ROLES.map((option) => (
              <label
                key={option.code}
                className={`role-option-card${role === option.code ? ' selected' : ''}`}
              >
                <input
                  type="radio"
                  name="role"
                  value={option.code}
                  checked={role === option.code}
                  onChange={() => setRole(option.code)}
                />
                <span className="role-option-title">{option.label}</span>
                <span className="role-option-desc">{option.description}</span>
              </label>
            ))}
          </div>
        </fieldset>

        <button type="submit" className="btn btn-primary btn-full" disabled={submitting}>
          {submitting ? 'Creating account...' : 'Create account'}
        </button>
      </form>

      <p className="auth-footer">
        Already have an account?{' '}
        <Link to="/login" className="inline-link">
          Sign in
        </Link>
      </p>
    </section>
  )
}
