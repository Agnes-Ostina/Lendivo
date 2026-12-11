import { Link } from 'react-router-dom'
import { useAuth } from '../context/useAuth'
import { getDefaultRouteForRoles, ROLE_METADATA } from '../types/auth'

export function HomePage() {
  const { isAuthenticated, user } = useAuth()
  const dashboardRoute = user ? getDefaultRouteForRoles(user.roles) : '/login'

  return (
    <section className="hero-card">
      <p className="eyebrow">MULTI-VENDOR RENTAL &amp; RELOCATION MARKETPLACE</p>
      <h1 className="hero-title">Welcome to Lendivo</h1>
      <p className="hero-intro">
        Discover, rent, lend, and manage items through one connected marketplace built for
        customers, rental shops, individual lenders, and relocating sellers.
      </p>

      {isAuthenticated && user ? (
        <div className="hero-actions">
          <Link to="/marketplace" className="btn btn-primary">
            Browse marketplace
          </Link>
          <Link to={dashboardRoute} className="btn btn-secondary">
            Go to my dashboard
          </Link>
          <span className="hero-signed-in">
            Signed in as <strong>{user.fullName}</strong> (
            {user.roles.map((role) => ROLE_METADATA[role].label).join(', ')})
          </span>
        </div>
      ) : (
        <div className="hero-actions">
          <Link to="/marketplace" className="btn btn-primary">
            Browse marketplace
          </Link>
          <Link to="/register" className="btn btn-secondary">
            Create an account
          </Link>
          <Link to="/login" className="btn btn-secondary">
            Sign in
          </Link>
        </div>
      )}
    </section>
  )
}
