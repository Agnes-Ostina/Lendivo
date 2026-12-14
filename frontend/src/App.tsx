import { Navigate, Route, Routes } from 'react-router-dom'
import { AppLayout } from './components/AppLayout'
import { ProtectedRoute } from './components/ProtectedRoute'
import { AdminPortalPage } from './pages/AdminPortalPage'
import { CustomerReservationsPage } from './pages/CustomerReservationsPage'
import { ForbiddenPage } from './pages/ForbiddenPage'
import { HomePage } from './pages/HomePage'
import { InventoryManagementPage } from './pages/InventoryManagementPage'
import { LoginPage } from './pages/LoginPage'
import { MarketplaceItemDetailPage } from './pages/MarketplaceItemDetailPage'
import { MarketplacePage } from './pages/MarketplacePage'
import { NotificationsPage } from './pages/NotificationsPage'
import { PaymentReturnPage } from './pages/PaymentReturnPage'
import { ProviderOnboardingPage } from './pages/ProviderOnboardingPage'
import { ProviderPaymentsPage } from './pages/ProviderPaymentsPage'
import { ProviderPricingRulesPage } from './pages/ProviderPricingRulesPage'
import { ProviderProfilePage } from './pages/ProviderProfilePage'
import { ProviderReservationsPage } from './pages/ProviderReservationsPage'
import { RegisterPage } from './pages/RegisterPage'
import { RelocationSellerPage } from './pages/RelocationSellerPage'
import { ReservationInspectionsPage } from './pages/ReservationInspectionsPage'
import { ReservationPaymentsPage } from './pages/ReservationPaymentsPage'
import { ReservationSettlementPage } from './pages/ReservationSettlementPage'
import { RoleDashboardPage } from './pages/RoleDashboardPage'
import { ShopManagementPage } from './pages/ShopManagementPage'
import { ShopRelocationReviewPage } from './pages/ShopRelocationReviewPage'
import { PROVIDER_ROLE_CODES } from './types/provider'

interface AppProps {
  enableNotificationPolling?: boolean
}

function App({ enableNotificationPolling }: AppProps = {}) {
  return (
    <Routes>
      <Route element={<AppLayout enableNotificationPolling={enableNotificationPolling} />}>
        <Route path="/" element={<HomePage />} />
        <Route path="/marketplace" element={<MarketplacePage />} />
        <Route path="/marketplace/items/:itemId" element={<MarketplaceItemDetailPage />} />
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route path="/payments/return" element={<PaymentReturnPage mode="return" />} />
        <Route path="/payments/cancel" element={<PaymentReturnPage mode="cancel" />} />
        <Route
          path="/forbidden"
          element={
            <ProtectedRoute>
              <ForbiddenPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/notifications"
          element={
            <ProtectedRoute>
              <NotificationsPage />
            </ProtectedRoute>
          }
        />

        <Route
          path="/dashboard/customer"
          element={
            <ProtectedRoute allowedRoles={['CUSTOMER']}>
              <RoleDashboardPage role="CUSTOMER" />
            </ProtectedRoute>
          }
        />
        <Route
          path="/dashboard/shop-owner"
          element={
            <ProtectedRoute allowedRoles={['SHOP_OWNER']}>
              <RoleDashboardPage role="SHOP_OWNER" />
            </ProtectedRoute>
          }
        />
        <Route
          path="/dashboard/lender"
          element={
            <ProtectedRoute allowedRoles={['INDIVIDUAL_LENDER']}>
              <RoleDashboardPage role="INDIVIDUAL_LENDER" />
            </ProtectedRoute>
          }
        />
        <Route
          path="/dashboard/relocation"
          element={
            <ProtectedRoute allowedRoles={['RELOCATION_SELLER']}>
              <RoleDashboardPage role="RELOCATION_SELLER" />
            </ProtectedRoute>
          }
        />
        <Route
          path="/dashboard/admin"
          element={
            <ProtectedRoute allowedRoles={['ADMIN']}>
              <AdminPortalPage section="dashboard" />
            </ProtectedRoute>
          }
        />
        <Route
          path="/admin/users"
          element={
            <ProtectedRoute allowedRoles={['ADMIN']}>
              <AdminPortalPage section="users" />
            </ProtectedRoute>
          }
        />
        <Route
          path="/admin/providers"
          element={
            <ProtectedRoute allowedRoles={['ADMIN']}>
              <AdminPortalPage section="providers" />
            </ProtectedRoute>
          }
        />
        <Route
          path="/admin/listings"
          element={
            <ProtectedRoute allowedRoles={['ADMIN']}>
              <AdminPortalPage section="listings" />
            </ProtectedRoute>
          }
        />
        <Route
          path="/admin/reservations"
          element={
            <ProtectedRoute allowedRoles={['ADMIN']}>
              <AdminPortalPage section="reservations" />
            </ProtectedRoute>
          }
        />
        <Route
          path="/admin/payments"
          element={
            <ProtectedRoute allowedRoles={['ADMIN']}>
              <AdminPortalPage section="payments" />
            </ProtectedRoute>
          }
        />
        <Route
          path="/admin/audit-logs"
          element={
            <ProtectedRoute allowedRoles={['ADMIN']}>
              <AdminPortalPage section="audit" />
            </ProtectedRoute>
          }
        />

        <Route
          path="/provider/onboarding"
          element={
            <ProtectedRoute allowedRoles={PROVIDER_ROLE_CODES}>
              <ProviderOnboardingPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/provider/profile"
          element={
            <ProtectedRoute allowedRoles={PROVIDER_ROLE_CODES}>
              <ProviderProfilePage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/shops"
          element={
            <ProtectedRoute allowedRoles={['SHOP_OWNER', 'ADMIN']}>
              <ShopManagementPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/shops/relocation-reviews"
          element={
            <ProtectedRoute allowedRoles={['SHOP_OWNER', 'ADMIN']}>
              <ShopRelocationReviewPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/relocation/submissions"
          element={
            <ProtectedRoute allowedRoles={['RELOCATION_SELLER']}>
              <RelocationSellerPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/inventory"
          element={
            <ProtectedRoute allowedRoles={['SHOP_OWNER', 'INDIVIDUAL_LENDER', 'ADMIN']}>
              <InventoryManagementPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/reservations"
          element={
            <ProtectedRoute allowedRoles={['CUSTOMER']}>
              <CustomerReservationsPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/provider/reservations"
          element={
            <ProtectedRoute allowedRoles={['SHOP_OWNER', 'INDIVIDUAL_LENDER', 'ADMIN']}>
              <ProviderReservationsPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/provider/pricing"
          element={
            <ProtectedRoute allowedRoles={['SHOP_OWNER', 'INDIVIDUAL_LENDER', 'ADMIN']}>
              <ProviderPricingRulesPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/provider/payments"
          element={
            <ProtectedRoute allowedRoles={['SHOP_OWNER', 'INDIVIDUAL_LENDER', 'ADMIN']}>
              <ProviderPaymentsPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/reservations/:reservationId/inspections"
          element={
            <ProtectedRoute
              allowedRoles={['CUSTOMER', 'SHOP_OWNER', 'INDIVIDUAL_LENDER', 'ADMIN']}
            >
              <ReservationInspectionsPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/reservations/:reservationId/settlement"
          element={
            <ProtectedRoute
              allowedRoles={['CUSTOMER', 'SHOP_OWNER', 'INDIVIDUAL_LENDER', 'ADMIN']}
            >
              <ReservationSettlementPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/reservations/:reservationId/payments"
          element={
            <ProtectedRoute
              allowedRoles={['CUSTOMER', 'SHOP_OWNER', 'INDIVIDUAL_LENDER', 'ADMIN']}
            >
              <ReservationPaymentsPage />
            </ProtectedRoute>
          }
        />

        <Route path="*" element={<Navigate to="/" replace />} />
      </Route>
    </Routes>
  )
}

export default App
