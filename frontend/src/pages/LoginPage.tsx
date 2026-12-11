import { useState, type FormEvent } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { PasswordField } from '../components/PasswordField'
import { useAuth } from '../context/useAuth'
import {
  ApiError,
  getDefaultRouteForRoles,
  ROLE_METADATA,
  type RoleCode,
} from '../types/auth'

interface LoginLocationState {
  from?: string
  registeredEmail?: string
  registrationSuccess?: boolean
}

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

function isPathAllowedForRoles(path: string, roles: readonly RoleCode[]): boolean {
  const matchedRole = (Object.keys(ROLE_METADATA) as RoleCode[]).find(
    (code) => path === ROLE_METADATA[code].route || path.startsWith(`${ROLE_METADATA[code].route}/`),
  )
  if (!matchedRole) {
    return true
  }
  return roles.includes(matchedRole)
}

export function LoginPage() {
  const { isAuthenticated, user, login, sessionNotice, clearSessionNotice } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const locationState = (location.state as LoginLocationState | null) ?? null

  const [email, setEmail] = useState(locationState?.registeredEmail ?? '')
  const [password, setPassword] = useState('')
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  if (isAuthenticated && user) {
    return <Navigate to={getDefaultRouteForRoles(user.roles)} replace />
  }

  const validate = (): Record<string, string> => {
    const errors: Record<string, string> = {}
    const trimmedEmail = email.trim()

    if (!trimmedEmail) {
      errors.email = 'Email address is required.'
    } else if (!EMAIL_PATTERN.test(trimmedEmail)) {
      errors.email = 'Enter a valid email address.'
    } else if (trimmedEmail.length > 255) {
      errors.email = 'Email address must not exceed 255 characters.'
    }

    if (!password) {
      errors.password = 'Password is required.'
    } else if (password.length > 72) {
      errors.password = 'Password must not exceed 72 characters.'
    }

    return errors
  }

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    clearSessionNotice()
    setFormError(null)

    const validationErrors = validate()
    if (Object.keys(validationErrors).length > 0) {
      setFieldErrors(validationErrors)
      return
    }

    setFieldErrors({})
    setSubmitting(true)
    try {
      const response = await login({ email: email.trim(), password })
      const requestedFrom = locationState?.from
      const destination =
        requestedFrom &&
        requestedFrom !== '/login' &&
        requestedFrom !== '/register' &&
        requestedFrom !== '/forbidden' &&
        isPathAllowedForRoles(requestedFrom, response.user.roles)
          ? requestedFrom
          : getDefaultRouteForRoles(response.user.roles)

      navigate(destination, { replace: true })
    } catch (error) {
      if (error instanceof ApiError) {
        setFormError(error.message)
        if (Object.keys(error.fieldErrors).length > 0) {
          setFieldErrors(error.fieldErrors)
        }
      } else {
        setFormError('Unable to sign in right now. Please try again.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <section className="auth-card" aria-labelledby="login-heading">
      <div className="auth-header">
        <p className="eyebrow">WELCOME BACK</p>
        <h1 id="login-heading" className="auth-title">
          Sign in to Lendivo
        </h1>
        <p className="auth-subtitle">
          Access your role-specific dashboard and marketplace tools.
        </p>
      </div>

      {locationState?.registrationSuccess && !formError && (
        <div className="alert alert-success" role="status">
          Account created successfully. Sign in with your email and password to continue.
        </div>
      )}

      {sessionNotice && !formError && (
        <div className="alert alert-info" role="status">
          {sessionNotice}
        </div>
      )}

      {formError && (
        <div className="alert alert-error" role="alert">
          {formError}
        </div>
      )}

      <form className="auth-form" onSubmit={handleSubmit} noValidate>
        <div className="form-field">
          <label className="form-label" htmlFor="login-email">
            Email address
          </label>
          <input
            id="login-email"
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
            aria-describedby={fieldErrors.email ? 'login-email-error' : undefined}
          />
          {fieldErrors.email && (
            <p id="login-email-error" className="field-error" role="alert">
              {fieldErrors.email}
            </p>
          )}
        </div>

        <PasswordField
          id="login-password"
          name="password"
          label="Password"
          value={password}
          onChange={(val) => {
            setPassword(val)
            if (fieldErrors.password) {
              setFieldErrors((prev) => ({ ...prev, password: '' }))
            }
          }}
          autoComplete="current-password"
          placeholder="Enter your password"
          error={fieldErrors.password}
          disabled={submitting}
        />

        <button type="submit" className="btn btn-primary btn-full" disabled={submitting}>
          {submitting ? 'Signing in...' : 'Sign in'}
        </button>
      </form>

      <p className="session-security-note">
        For security, your access token is kept in memory only. Refreshing the browser clears your
        session and requires signing in again.
      </p>

      <p className="auth-footer">
        New to Lendivo?{' '}
        <Link to="/register" className="inline-link">
          Create an account
        </Link>
      </p>
    </section>
  )
}
