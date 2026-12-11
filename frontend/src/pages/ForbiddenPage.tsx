import { Link, useLocation } from 'react-router-dom'
import { useAuth } from '../context/useAuth'
import { getDefaultRouteForRoles, ROLE_METADATA, type RoleCode } from '../types/auth'

interface ForbiddenLocationState {
  attemptedPath?: string
  requiredRoles?: RoleCode[]
}

export function ForbiddenPage() {
  const { user, isAuthenticated } = useAuth()
  const location = useLocation()
  const state = (location.state as ForbiddenLocationState | null) ?? null

  const fallbackRoute = isAuthenticated && user ? getDefaultRouteForRoles(user.roles) : '/login'

  return (
    <section className="status-card" aria-labelledby="forbidden-heading">
      <p className="eyebrow eyebrow-warn">403 · ACCESS DENIED</p>
      <h1 id="forbidden-heading" className="status-title">
        You do not have permission to view this page
      </h1>
      <p className="status-copy">
        Your account does not include the required role for this area. Your session remains active.
      </p>

      {state?.requiredRoles && state.requiredRoles.length > 0 && (
        <p className="status-meta">
          Required role:{' '}
          <strong>
            {state.requiredRoles.map((role) => ROLE_METADATA[role].label).join(', ')}
          </strong>
        </p>
      )}

      {user && (
        <p className="status-meta">
          Signed in as <strong>{user.email}</strong> with role(s):{' '}
          <strong>{user.roles.map((role) => ROLE_METADATA[role].label).join(', ')}</strong>
        </p>
      )}

      <div className="status-actions">
        <Link to={fallbackRoute} className="btn btn-primary">
          {isAuthenticated ? 'Return to my dashboard' : 'Go to sign in'}
        </Link>
      </div>
    </section>
  )
}
