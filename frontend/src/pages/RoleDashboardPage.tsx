import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useAuth } from '../context/useAuth'
import { ApiError, ROLE_METADATA, type RoleCode } from '../types/auth'
import { isProviderUser } from '../types/provider'

interface RoleDashboardPageProps {
  role: RoleCode
}

export function RoleDashboardPage({ role }: RoleDashboardPageProps) {
  const { user, expiresAt, refreshCurrentUser, verifyRoleAccess } = useAuth()
  const metadata = ROLE_METADATA[role]

  const [refreshingProfile, setRefreshingProfile] = useState(false)
  const [verifyingAccess, setVerifyingAccess] = useState(false)
  const [feedback, setFeedback] = useState<{
    kind: 'success' | 'error' | 'info'
    message: string
  } | null>(null)

  const handleRefreshProfile = async () => {
    setRefreshingProfile(true)
    setFeedback(null)
    try {
      const updated = await refreshCurrentUser()
      if (updated) {
        setFeedback({
          kind: 'success',
          message: `Verified active session with /api/auth/me for ${updated.email}.`,
        })
      }
    } catch (error) {
      if (error instanceof ApiError) {
        setFeedback({ kind: 'error', message: error.message })
      } else {
        setFeedback({ kind: 'error', message: 'Unable to refresh account profile.' })
      }
    } finally {
      setRefreshingProfile(false)
    }
  }

  const handleVerifyRoleAccess = async () => {
    setVerifyingAccess(true)
    setFeedback(null)
    try {
      const result = await verifyRoleAccess(role)
      setFeedback({
        kind: 'success',
        message: `Backend verified ${ROLE_METADATA[result.role].label} access (authorized: ${String(result.authorized)}).`,
      })
    } catch (error) {
      if (error instanceof ApiError) {
        setFeedback({
          kind: error.status === 403 ? 'error' : 'info',
          message: error.message,
        })
      } else {
        setFeedback({ kind: 'error', message: 'Unable to verify backend authorization.' })
      }
    } finally {
      setVerifyingAccess(false)
    }
  }

  return (
    <section className="dashboard-card" aria-labelledby="dashboard-heading">
      <div className="dashboard-header">
        <p className="eyebrow">{metadata.label.toUpperCase()} WORKSPACE</p>
        <h1 id="dashboard-heading" className="dashboard-title">
          {metadata.label} Dashboard
        </h1>
        <p className="dashboard-summary">{metadata.summary}</p>
      </div>

      {feedback && (
        <div
          className={`alert alert-${feedback.kind}`}
          role={feedback.kind === 'error' ? 'alert' : 'status'}
        >
          {feedback.message}
        </div>
      )}

      {user && (
        <div className="account-panel">
          <h2 className="panel-title">Authenticated account</h2>
          <dl className="account-details">
            <div>
              <dt>Full name</dt>
              <dd>{user.fullName}</dd>
            </div>
            <div>
              <dt>Email</dt>
              <dd>{user.email}</dd>
            </div>
            <div>
              <dt>Account status</dt>
              <dd>{user.accountStatus}</dd>
            </div>
            <div>
              <dt>Assigned roles</dt>
              <dd>{user.roles.map((r) => ROLE_METADATA[r].label).join(', ')}</dd>
            </div>
            {expiresAt && (
              <div>
                <dt>Session expires</dt>
                <dd>{new Date(expiresAt).toLocaleTimeString()}</dd>
              </div>
            )}
          </dl>

          <div className="panel-actions">
            <button
              type="button"
              className="btn btn-secondary"
              onClick={handleRefreshProfile}
              disabled={refreshingProfile || verifyingAccess}
            >
              {refreshingProfile ? 'Verifying session...' : 'Verify session (/api/auth/me)'}
            </button>
            <button
              type="button"
              className="btn btn-primary"
              onClick={handleVerifyRoleAccess}
              disabled={refreshingProfile || verifyingAccess}
            >
              {verifyingAccess ? 'Checking access...' : `Check ${metadata.label} API access`}
            </button>
            {isProviderUser([role]) && (
              <Link to="/provider/profile" className="btn btn-secondary">
                Manage provider profile
              </Link>
            )}
            {(role === 'SHOP_OWNER' || role === 'ADMIN') && (
              <>
                <Link to="/shops" className="btn btn-secondary">
                  {role === 'SHOP_OWNER' ? 'Manage rental shops' : 'View rental shops'}
                </Link>
                <Link to="/shops/relocation-reviews" className="btn btn-secondary">
                  Relocation shop reviews
                </Link>
              </>
            )}
            {(role === 'SHOP_OWNER' || role === 'INDIVIDUAL_LENDER' || role === 'ADMIN') && (
              <>
                <Link to="/inventory" className="btn btn-secondary">
                  {role === 'ADMIN' ? 'View rental inventory' : 'Manage rental inventory'}
                </Link>
                <Link to="/provider/reservations" className="btn btn-secondary">
                  {role === 'ADMIN' ? 'View reservations' : 'Manage reservations'}
                </Link>
                <Link to="/provider/pricing" className="btn btn-secondary">
                  {role === 'ADMIN' ? 'View pricing rules' : 'Manage pricing rules'}
                </Link>
                <Link to="/provider/payments" className="btn btn-secondary">
                  {role === 'ADMIN' ? 'View payments' : 'Manage payments'}
                </Link>
              </>
            )}
            {role === 'CUSTOMER' && (
              <Link to="/reservations" className="btn btn-secondary">
                My reservations
              </Link>
            )}
            {role === 'RELOCATION_SELLER' && (
              <Link to="/relocation/submissions" className="btn btn-secondary">
                Sell household items to shops
              </Link>
            )}
            <Link to="/marketplace" className="btn btn-secondary">
              Browse marketplace
            </Link>
          </div>
        </div>
      )}

      <p className="dashboard-placeholder-note">
        This placeholder workspace confirms authenticated role routing for Issue #5. Role-specific
        marketplace workflows will be built in subsequent issues. Your session is stored in memory
        only; refreshing the browser clears it and requires signing in again.
      </p>
    </section>
  )
}
