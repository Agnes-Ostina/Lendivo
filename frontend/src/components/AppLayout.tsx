import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/useAuth'
import { getAllowedRoleRoutes, ROLE_METADATA } from '../types/auth'
import { isProviderUser } from '../types/provider'
import { NotificationBell } from './NotificationBell'

interface AppLayoutProps {
  enableNotificationPolling?: boolean
}

export function AppLayout({
  enableNotificationPolling = import.meta.env.MODE !== 'test',
}: AppLayoutProps) {
  const { isAuthenticated, user, logout } = useAuth()
  const navigate = useNavigate()

  const allowedRoutes = user ? getAllowedRoleRoutes(user.roles) : []
  const showProviderNav = user ? isProviderUser(user.roles) : false
  const showShopsNav = user
    ? user.roles.includes('SHOP_OWNER') || user.roles.includes('ADMIN')
    : false
  const showInventoryNav = user
    ? user.roles.includes('SHOP_OWNER') ||
      user.roles.includes('INDIVIDUAL_LENDER') ||
      user.roles.includes('ADMIN')
    : false
  const showCustomerReservationsNav = user ? user.roles.includes('CUSTOMER') : false
  const showRelocationSellerNav = user ? user.roles.includes('RELOCATION_SELLER') : false

  const handleLogout = () => {
    logout('You have been signed out.')
    navigate('/login', { replace: true })
  }

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="topbar-inner">
          <Link to="/" className="brand">
            <span className="brand-mark" aria-hidden="true">
              L
            </span>
            <span className="brand-text">Lendivo</span>
          </Link>

          <nav className="nav-links" aria-label="Primary navigation">
            {!isAuthenticated ? (
              <>
                <NavLink
                  to="/"
                  end
                  className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
                >
                  Home
                </NavLink>
                <NavLink
                  to="/marketplace"
                  className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
                >
                  Marketplace
                </NavLink>
                <NavLink
                  to="/login"
                  className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
                >
                  Sign in
                </NavLink>
                <NavLink
                  to="/register"
                  className={({ isActive }) =>
                    `nav-link nav-link-cta${isActive ? ' active' : ''}`
                  }
                >
                  Create account
                </NavLink>
              </>
            ) : (
              <>
                <NavLink
                  to="/marketplace"
                  className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
                >
                  Marketplace
                </NavLink>
                {allowedRoutes.map((roleRoute) => (
                  <NavLink
                    key={roleRoute.code}
                    to={roleRoute.route}
                    className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
                  >
                    {roleRoute.navLabel} Dashboard
                  </NavLink>
                ))}
                {showProviderNav && (
                  <NavLink
                    to="/provider/profile"
                    className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
                  >
                    Provider Profile
                  </NavLink>
                )}
                {showShopsNav && (
                  <>
                    <NavLink
                      to="/shops"
                      className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
                    >
                      Shops
                    </NavLink>
                    <NavLink
                      to="/shops/relocation-reviews"
                      className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
                    >
                      Relocation Reviews
                    </NavLink>
                  </>
                )}
                {showInventoryNav && (
                  <>
                    <NavLink
                      to="/inventory"
                      className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
                    >
                      Inventory
                    </NavLink>
                    <NavLink
                      to="/provider/reservations"
                      className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
                    >
                      Reservations
                    </NavLink>
                    <NavLink
                      to="/provider/pricing"
                      className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
                    >
                      Pricing Rules
                    </NavLink>
                    <NavLink
                      to="/provider/payments"
                      className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
                    >
                      Payments
                    </NavLink>
                  </>
                )}
                {showCustomerReservationsNav && (
                  <NavLink
                    to="/reservations"
                    className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
                  >
                    My Reservations
                  </NavLink>
                )}
                {showRelocationSellerNav && (
                  <NavLink
                    to="/relocation/submissions"
                    className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
                  >
                    Sell to Shops
                  </NavLink>
                )}
                <NotificationBell autoFetch={enableNotificationPolling} />
                <div className="nav-user">
                  <span className="nav-user-name">{user?.fullName}</span>
                  <div className="nav-role-badges">
                    {user?.roles.map((role) => (
                      <span key={role} className="role-badge">
                        {ROLE_METADATA[role].label}
                      </span>
                    ))}
                  </div>
                </div>
                <button type="button" className="btn btn-secondary btn-sm" onClick={handleLogout}>
                  Log out
                </button>
              </>
            )}
          </nav>
        </div>
      </header>

      <main className="main-content">
        <Outlet />
      </main>
    </div>
  )
}
