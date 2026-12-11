import { useEffect, useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { ProviderProfileForm } from '../components/ProviderProfileForm'
import { VerificationStatusBanner } from '../components/VerificationStatusBanner'
import { useAuth } from '../context/useAuth'
import { providerApi } from '../services/providerApi'
import { ApiError, ROLE_METADATA } from '../types/auth'
import {
  getProviderTypesForRoles,
  type ProviderFormValues,
  type ProviderProfile,
  type ProviderType,
} from '../types/provider'

interface ProfileLocationState {
  profileCreated?: boolean
  providerType?: ProviderType
}

export function ProviderProfilePage() {
  const { user, accessToken, logout } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const locationState = (location.state as ProfileLocationState | null) ?? null

  const providerTypes = user ? getProviderTypesForRoles(user.roles) : []
  const initialType =
    locationState?.providerType && providerTypes.includes(locationState.providerType)
      ? locationState.providerType
      : (providerTypes[0] ?? null)

  const [selectedType, setSelectedType] = useState<ProviderType | null>(initialType)
  const [profile, setProfile] = useState<ProviderProfile | null>(null)
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [editing, setEditing] = useState(false)
  const [saving, setSaving] = useState(false)
  const [saveError, setSaveError] = useState<string | null>(null)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [successMessage, setSuccessMessage] = useState<string | null>(
    locationState?.profileCreated ? 'Provider profile created successfully.' : null,
  )

  useEffect(() => {
    if (!accessToken || !selectedType) {
      setLoading(false)
      return
    }
    let active = true
    setLoading(true)
    setLoadError(null)
    setEditing(false)

    providerApi
      .getProfile(accessToken, selectedType)
      .then((fetched) => {
        if (!active) {
          return
        }
        setProfile(fetched)
        setLoading(false)
      })
      .catch((error: unknown) => {
        if (!active) {
          return
        }
        if (error instanceof ApiError) {
          if (error.status === 401) {
            logout(error.message)
            navigate('/login', { replace: true })
            return
          }
          if (error.status === 404 && error.code === 'PROVIDER_PROFILE_NOT_FOUND') {
            navigate('/provider/onboarding', { replace: true })
            return
          }
          setLoadError(error.message)
        } else {
          setLoadError('Unable to load your provider profile right now.')
        }
        setLoading(false)
      })

    return () => {
      active = false
    }
  }, [accessToken, selectedType, logout, navigate])

  if (!user || !selectedType) {
    return null
  }

  const handleUpdate = async (values: ProviderFormValues) => {
    if (!accessToken || !profile) {
      logout('Your session has expired. Please sign in again.')
      navigate('/login', { replace: true })
      return
    }

    setSaving(true)
    setSaveError(null)
    setFieldErrors({})
    setSuccessMessage(null)

    try {
      const updated = await providerApi.updateProfile(
        accessToken,
        {
          displayName: values.displayName,
          contactPersonName: values.contactPersonName,
          contactEmail: values.contactEmail,
          contactPhone: values.contactPhone,
          addressLine: values.addressLine,
          city: values.city,
          district: values.district,
          postalCode: values.postalCode,
          description: values.description,
          nicNumber: profile.providerType === 'INDIVIDUAL_LENDER' ? values.nicNumber : undefined,
        },
        profile.providerType,
      )
      setProfile(updated)
      setEditing(false)
      setSuccessMessage('Provider profile updated successfully.')
    } catch (error) {
      if (error instanceof ApiError) {
        if (error.status === 401) {
          logout(error.message)
          navigate('/login', { replace: true })
          return
        }
        setSaveError(error.message)
        if (Object.keys(error.fieldErrors).length > 0) {
          setFieldErrors(error.fieldErrors)
        }
      } else {
        setSaveError('Unable to update your provider profile right now. Please try again.')
      }
    } finally {
      setSaving(false)
    }
  }

  return (
    <section className="dashboard-card" aria-labelledby="provider-profile-heading">
      <div className="dashboard-header dashboard-header-row">
        <div>
          <p className="eyebrow">PROVIDER PROFILE</p>
          <h1 id="provider-profile-heading" className="dashboard-title">
            {profile ? profile.displayName : `${ROLE_METADATA[selectedType].label} Profile`}
          </h1>
          <p className="dashboard-summary">
            Manage your provider contact details and track onboarding verification status.
          </p>
        </div>

        {profile && !editing && (
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => {
              setSaveError(null)
              setFieldErrors({})
              setSuccessMessage(null)
              setEditing(true)
            }}
          >
            Edit profile
          </button>
        )}
      </div>

      {providerTypes.length > 1 && (
        <div className="provider-type-tabs" role="tablist" aria-label="Select provider profile">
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

      {successMessage && (
        <div className="alert alert-success" role="status">
          {successMessage}
        </div>
      )}

      {loading ? (
        <p className="loading-state" role="status">
          Loading provider profile...
        </p>
      ) : loadError ? (
        <div className="alert alert-error" role="alert">
          {loadError}
        </div>
      ) : profile ? (
        <>
          <VerificationStatusBanner
            providerType={profile.providerType}
            status={profile.verificationStatus}
            eligibleToPublishListings={profile.eligibleToPublishListings}
          />

          {editing ? (
            <ProviderProfileForm
              providerType={profile.providerType}
              initialValues={{
                displayName: profile.displayName,
                contactPersonName: profile.contactPersonName ?? '',
                contactEmail: profile.contactEmail,
                contactPhone: profile.contactPhone,
                addressLine: profile.addressLine,
                city: profile.city,
                district: profile.district,
                postalCode: profile.postalCode ?? '',
                description: profile.description ?? '',
                nicNumber: profile.nicNumber ?? '',
              }}
              submitLabel="Save changes"
              submittingLabel="Saving changes..."
              submitting={saving}
              serverError={saveError}
              serverFieldErrors={fieldErrors}
              onSubmit={handleUpdate}
              onCancel={() => {
                setEditing(false)
                setSaveError(null)
                setFieldErrors({})
              }}
            />
          ) : (
            <div className="account-panel">
              <h2 className="panel-title">Profile details</h2>
              <dl className="account-details">
                <div>
                  <dt>Provider type</dt>
                  <dd>{ROLE_METADATA[profile.providerType].label}</dd>
                </div>
                <div>
                  <dt>Verification status</dt>
                  <dd>{profile.verificationStatus.replace('_', ' ')}</dd>
                </div>
                <div>
                  <dt>Display name</dt>
                  <dd>{profile.displayName}</dd>
                </div>
                {profile.contactPersonName && (
                  <div>
                    <dt>Contact person</dt>
                    <dd>{profile.contactPersonName}</dd>
                  </div>
                )}
                <div>
                  <dt>Contact email</dt>
                  <dd>{profile.contactEmail}</dd>
                </div>
                <div>
                  <dt>Contact phone</dt>
                  <dd>{profile.contactPhone}</dd>
                </div>
                <div>
                  <dt>Address</dt>
                  <dd>{profile.addressLine}</dd>
                </div>
                <div>
                  <dt>City / District</dt>
                  <dd>
                    {profile.city}, {profile.district}
                  </dd>
                </div>
                {profile.postalCode && (
                  <div>
                    <dt>Postal code</dt>
                    <dd>{profile.postalCode}</dd>
                  </div>
                )}
                {profile.providerType === 'INDIVIDUAL_LENDER' && profile.nicNumber && (
                  <div>
                    <dt>NIC number (format check)</dt>
                    <dd>{profile.nicNumber}</dd>
                  </div>
                )}
              </dl>

              {profile.description && (
                <div className="profile-description-block">
                  <h3>Description</h3>
                  <p>{profile.description}</p>
                </div>
              )}
            </div>
          )}
        </>
      ) : null}
    </section>
  )
}
