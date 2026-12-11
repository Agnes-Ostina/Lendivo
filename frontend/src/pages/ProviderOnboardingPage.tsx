import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ProviderProfileForm } from '../components/ProviderProfileForm'
import { useAuth } from '../context/useAuth'
import { providerApi } from '../services/providerApi'
import { ApiError, ROLE_METADATA } from '../types/auth'
import {
  getProviderTypesForRoles,
  type ProviderFormValues,
  type ProviderType,
} from '../types/provider'

export function ProviderOnboardingPage() {
  const { user, accessToken, logout } = useAuth()
  const navigate = useNavigate()

  const providerTypes = user ? getProviderTypesForRoles(user.roles) : []
  const [selectedType, setSelectedType] = useState<ProviderType | null>(providerTypes[0] ?? null)
  const [checkingStatus, setCheckingStatus] = useState(true)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const [submitError, setSubmitError] = useState<string | null>(null)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})

  useEffect(() => {
    if (!accessToken || !selectedType) {
      setCheckingStatus(false)
      return
    }
    let active = true
    setCheckingStatus(true)
    setLoadError(null)

    providerApi
      .getStatus(accessToken, selectedType)
      .then((status) => {
        if (!active) {
          return
        }
        if (status.hasProfile) {
          navigate('/provider/profile', { replace: true })
          return
        }
        setCheckingStatus(false)
      })
      .catch((error: unknown) => {
        if (!active) {
          return
        }
        if (error instanceof ApiError && error.status === 401) {
          logout(error.message)
          navigate('/login', { replace: true })
          return
        }
        setLoadError(
          error instanceof ApiError
            ? error.message
            : 'Unable to check your onboarding status right now.',
        )
        setCheckingStatus(false)
      })

    return () => {
      active = false
    }
  }, [accessToken, selectedType, logout, navigate])

  if (!user || !selectedType) {
    return null
  }

  const initialValues: ProviderFormValues = {
    displayName: '',
    contactPersonName: selectedType === 'SHOP_OWNER' ? user.fullName : '',
    contactEmail: user.email,
    contactPhone: user.phoneNumber ?? '',
    addressLine: '',
    city: '',
    district: '',
    postalCode: '',
    description: '',
    nicNumber: '',
  }

  const handleCreate = async (values: ProviderFormValues) => {
    if (!accessToken) {
      logout('Your session has expired. Please sign in again.')
      navigate('/login', { replace: true })
      return
    }

    setSubmitting(true)
    setSubmitError(null)
    setFieldErrors({})
    try {
      await providerApi.createProfile(accessToken, {
        providerType: selectedType,
        displayName: values.displayName,
        contactPersonName: values.contactPersonName,
        contactEmail: values.contactEmail,
        contactPhone: values.contactPhone,
        addressLine: values.addressLine,
        city: values.city,
        district: values.district,
        postalCode: values.postalCode,
        description: values.description,
        nicNumber: selectedType === 'INDIVIDUAL_LENDER' ? values.nicNumber : undefined,
      })

      navigate('/provider/profile', {
        replace: true,
        state: {
          profileCreated: true,
          providerType: selectedType,
        },
      })
    } catch (error) {
      if (error instanceof ApiError) {
        if (error.status === 401) {
          logout(error.message)
          navigate('/login', { replace: true })
          return
        }
        setSubmitError(error.message)
        if (Object.keys(error.fieldErrors).length > 0) {
          setFieldErrors(error.fieldErrors)
        }
      } else {
        setSubmitError('Unable to create your provider profile right now. Please try again.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <section className="dashboard-card" aria-labelledby="provider-onboarding-heading">
      <div className="dashboard-header">
        <p className="eyebrow">PROVIDER ONBOARDING</p>
        <h1 id="provider-onboarding-heading" className="dashboard-title">
          Complete your {ROLE_METADATA[selectedType].label} profile
        </h1>
        <p className="dashboard-summary">
          {selectedType === 'SHOP_OWNER' &&
            'Provide your rental shop contact and location details to submit your shop for administrator approval.'}
          {selectedType === 'INDIVIDUAL_LENDER' &&
            'Provide your contact details, location, and NIC format for manual administrator review.'}
          {selectedType === 'RELOCATION_SELLER' &&
            'Provide your contact and location details to complete your relocation seller onboarding.'}
        </p>
      </div>

      {providerTypes.length > 1 && (
        <div className="provider-type-tabs" role="tablist" aria-label="Select provider role">
          {providerTypes.map((type) => (
            <button
              key={type}
              type="button"
              role="tab"
              aria-selected={selectedType === type}
              className={`btn btn-sm ${selectedType === type ? 'btn-primary' : 'btn-secondary'}`}
              onClick={() => setSelectedType(type)}
            >
              {ROLE_METADATA[type].label}
            </button>
          ))}
        </div>
      )}

      {checkingStatus ? (
        <p className="loading-state" role="status">
          Checking onboarding status...
        </p>
      ) : loadError ? (
        <div className="alert alert-error" role="alert">
          {loadError}
        </div>
      ) : (
        <ProviderProfileForm
          key={selectedType}
          providerType={selectedType}
          initialValues={initialValues}
          submitLabel={
            selectedType === 'RELOCATION_SELLER'
              ? 'Complete onboarding'
              : 'Submit profile for review'
          }
          submittingLabel="Saving profile..."
          submitting={submitting}
          serverError={submitError}
          serverFieldErrors={fieldErrors}
          onSubmit={handleCreate}
        />
      )}
    </section>
  )
}
