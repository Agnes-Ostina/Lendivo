import { useCallback, useEffect, useState } from 'react'
import { NavLink, useNavigate } from 'react-router-dom'
import { ConfirmDialog } from '../components/ConfirmDialog'
import { useAuth } from '../context/useAuth'
import { adminApi } from '../services/adminApi'
import { catalogueApi } from '../services/catalogueApi'
import {
  ADMIN_ACTION_LABELS,
  type AdminActionType,
  type AdminAuditLog,
  type AdminDashboardSummary,
  type AdminListingDetail,
  type AdminListingSummary,
  type AdminPageResponse,
  type AdminPaymentSummary,
  type AdminProviderDetail,
  type AdminProviderSummary,
  type AdminReservationSummary,
  type AdminTargetEntityType,
  type AdminUserDetail,
  type AdminUserSummary,
} from '../types/admin'
import { ApiError, ROLE_METADATA, type RoleCode } from '../types/auth'
import {
  formatCurrency,
  LISTING_STATUS_LABELS,
  RENTAL_RATE_UNIT_SHORT,
  type ItemCategory,
  type ListingStatus,
} from '../types/catalogue'
import {
  PAYMENT_METHOD_LABELS,
  PAYMENT_PURPOSE_LABELS,
  PAYMENT_STATUS_LABELS,
  paymentStatusPillClass,
  type PaymentMethod,
  type PaymentStatus,
  type PaymentTransaction,
} from '../types/payment'
import type { ProviderType, VerificationStatus } from '../types/provider'
import {
  RESERVATION_STATUS_FILTER_OPTIONS,
  RESERVATION_STATUS_LABELS,
  reservationStatusPillClass,
  type ReservationDetail,
} from '../types/reservation'

export type AdminSection =
  | 'dashboard'
  | 'users'
  | 'providers'
  | 'listings'
  | 'reservations'
  | 'payments'
  | 'audit'

interface AdminPortalPageProps {
  section: AdminSection
}

type AdminConfirmAction =
  | { type: 'disable-user'; user: AdminUserDetail; reason: string }
  | { type: 'reactivate-user'; user: AdminUserDetail; reason: string }
  | { type: 'approve-provider'; provider: AdminProviderDetail; reason: string }
  | { type: 'reject-provider'; provider: AdminProviderDetail; reason: string }
  | { type: 'deactivate-listing'; listing: AdminListingDetail; reason: string }
  | { type: 'reactivate-listing'; listing: AdminListingDetail; reason: string }

const PROVIDER_TYPE_LABELS: Record<ProviderType, string> = {
  SHOP_OWNER: 'Shop Owner',
  INDIVIDUAL_LENDER: 'Individual Lender',
  RELOCATION_SELLER: 'Relocation Seller',
}

const VERIFICATION_LABELS: Record<VerificationStatus, string> = {
  PENDING: 'Pending Review',
  APPROVED: 'Approved',
  REJECTED: 'Rejected',
  NOT_REQUIRED: 'Not Required',
}

const TARGET_ENTITY_LABELS: Record<AdminTargetEntityType, string> = {
  USER: 'User Account',
  PROVIDER_PROFILE: 'Provider Profile',
  RENTAL_ITEM: 'Rental Listing',
}

const ADMIN_TABS: Array<{ section: AdminSection; to: string; label: string }> = [
  { section: 'dashboard', to: '/dashboard/admin', label: 'Overview' },
  { section: 'users', to: '/admin/users', label: 'Users' },
  { section: 'providers', to: '/admin/providers', label: 'Providers' },
  { section: 'listings', to: '/admin/listings', label: 'Listings' },
  { section: 'reservations', to: '/admin/reservations', label: 'Reservations' },
  { section: 'payments', to: '/admin/payments', label: 'Payments' },
  { section: 'audit', to: '/admin/audit-logs', label: 'Audit Logs' },
]

function formatDateTime(iso: string | null | undefined): string {
  if (!iso) return '—'
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return iso
  return date.toLocaleString('en-LK', {
    year: 'numeric',
    month: 'short',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  })
}

function accountStatusPillClass(status: string): string {
  return status.toUpperCase() === 'ACTIVE'
    ? 'status-pill status-pill-approved'
    : 'status-pill status-pill-rejected'
}

function verificationPillClass(status: VerificationStatus): string {
  switch (status) {
    case 'APPROVED':
      return 'status-pill status-pill-approved'
    case 'PENDING':
      return 'status-pill status-pill-pending'
    case 'REJECTED':
      return 'status-pill status-pill-rejected'
    case 'NOT_REQUIRED':
      return 'status-pill'
  }
}

function listingStatusPillClass(status: ListingStatus): string {
  switch (status) {
    case 'PUBLISHED':
      return 'status-pill status-pill-approved'
    case 'DRAFT':
      return 'status-pill status-pill-pending'
    case 'UNPUBLISHED':
    case 'DEACTIVATED':
      return 'status-pill status-pill-rejected'
  }
}

function DistributionChart({
  title,
  entries,
}: {
  title: string
  entries: Array<{ label: string; count: number }>
}) {
  const total = entries.reduce((sum, e) => sum + e.count, 0)
  return (
    <div className="admin-chart-card">
      <h3 className="admin-chart-title">{title}</h3>
      {total === 0 ? (
        <p className="field-hint">No records recorded yet.</p>
      ) : (
        <div className="admin-bar-list">
          {entries.map((entry) => {
            const pct = total > 0 ? Math.round((entry.count / total) * 100) : 0
            return (
              <div key={entry.label} className="admin-bar-row">
                <div className="admin-bar-meta">
                  <span>{entry.label}</span>
                  <strong>
                    {entry.count} ({pct}%)
                  </strong>
                </div>
                <div className="admin-bar-track" aria-hidden="true">
                  <div className="admin-bar-fill" style={{ width: `${pct}%` }} />
                </div>
              </div>
            )
          })}
        </div>
      )}
    </div>
  )
}

function PaginationBar({
  page,
  totalPages,
  totalElements,
  hasPrevious,
  hasNext,
  onPageChange,
}: {
  page: number
  totalPages: number
  totalElements: number
  hasPrevious: boolean
  hasNext: boolean
  onPageChange: (nextPage: number) => void
}) {
  return (
    <div className="admin-pagination">
      <span className="field-hint">
        Showing page {totalPages === 0 ? 0 : page + 1} of {totalPages} ({totalElements} total)
      </span>
      <div className="action-row">
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          disabled={!hasPrevious}
          onClick={() => onPageChange(Math.max(0, page - 1))}
        >
          Previous
        </button>
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          disabled={!hasNext}
          onClick={() => onPageChange(page + 1)}
        >
          Next
        </button>
      </div>
    </div>
  )
}

export function AdminPortalPage({ section }: AdminPortalPageProps) {
  const { accessToken, user: currentUser, logout } = useAuth()
  const navigate = useNavigate()

  const [feedback, setFeedback] = useState<{ kind: 'success' | 'error'; message: string } | null>(
    null,
  )
  const [confirmAction, setConfirmAction] = useState<AdminConfirmAction | null>(null)
  const [confirming, setConfirming] = useState(false)

  // Dashboard summary
  const [summary, setSummary] = useState<AdminDashboardSummary | null>(null)
  const [loadingSummary, setLoadingSummary] = useState(false)

  // Users
  const [userSearch, setUserSearch] = useState('')
  const [userRoleFilter, setUserRoleFilter] = useState<'ALL' | RoleCode>('ALL')
  const [userStatusFilter, setUserStatusFilter] = useState<'ALL' | 'ACTIVE' | 'DISABLED'>('ALL')
  const [userPage, setUserPage] = useState(0)
  const [usersData, setUsersData] = useState<AdminPageResponse<AdminUserSummary> | null>(null)
  const [selectedUser, setSelectedUser] = useState<AdminUserDetail | null>(null)
  const [userActionReason, setUserActionReason] = useState('')
  const [loadingUsers, setLoadingUsers] = useState(false)

  // Providers
  const [providerSearch, setProviderSearch] = useState('')
  const [providerTypeFilter, setProviderTypeFilter] = useState<'ALL' | ProviderType>('ALL')
  const [providerStatusFilter, setProviderStatusFilter] = useState<'ALL' | VerificationStatus>(
    'ALL',
  )
  const [providerPage, setProviderPage] = useState(0)
  const [providersData, setProvidersData] =
    useState<AdminPageResponse<AdminProviderSummary> | null>(null)
  const [selectedProvider, setSelectedProvider] = useState<AdminProviderDetail | null>(null)
  const [providerActionReason, setProviderActionReason] = useState('')
  const [loadingProviders, setLoadingProviders] = useState(false)

  // Listings
  const [categories, setCategories] = useState<ItemCategory[]>([])
  const [listingSearch, setListingSearch] = useState('')
  const [listingCategoryFilter, setListingCategoryFilter] = useState<string>('ALL')
  const [listingStatusFilter, setListingStatusFilter] = useState<'ALL' | ListingStatus>('ALL')
  const [listingPage, setListingPage] = useState(0)
  const [listingsData, setListingsData] = useState<AdminPageResponse<AdminListingSummary> | null>(
    null,
  )
  const [selectedListing, setSelectedListing] = useState<AdminListingDetail | null>(null)
  const [listingActionReason, setListingActionReason] = useState('')
  const [loadingListings, setLoadingListings] = useState(false)

  // Reservations
  const [reservationSearch, setReservationSearch] = useState('')
  const [reservationStatusFilter, setReservationStatusFilter] = useState<string>('ALL')
  const [reservationFromDate, setReservationFromDate] = useState('')
  const [reservationToDate, setReservationToDate] = useState('')
  const [reservationPage, setReservationPage] = useState(0)
  const [reservationsData, setReservationsData] =
    useState<AdminPageResponse<AdminReservationSummary> | null>(null)
  const [selectedReservation, setSelectedReservation] = useState<ReservationDetail | null>(null)
  const [loadingReservations, setLoadingReservations] = useState(false)

  // Payments
  const [paymentSearch, setPaymentSearch] = useState('')
  const [paymentStatusFilter, setPaymentStatusFilter] = useState<'ALL' | PaymentStatus>('ALL')
  const [paymentMethodFilter, setPaymentMethodFilter] = useState<'ALL' | PaymentMethod>('ALL')
  const [paymentFromDate, setPaymentFromDate] = useState('')
  const [paymentToDate, setPaymentToDate] = useState('')
  const [paymentPage, setPaymentPage] = useState(0)
  const [paymentsData, setPaymentsData] = useState<AdminPageResponse<AdminPaymentSummary> | null>(
    null,
  )
  const [selectedPayment, setSelectedPayment] = useState<PaymentTransaction | null>(null)
  const [loadingPayments, setLoadingPayments] = useState(false)

  // Audit logs
  const [auditActionFilter, setAuditActionFilter] = useState<'ALL' | AdminActionType>('ALL')
  const [auditEntityFilter, setAuditEntityFilter] = useState<'ALL' | AdminTargetEntityType>('ALL')
  const [auditFromDate, setAuditFromDate] = useState('')
  const [auditToDate, setAuditToDate] = useState('')
  const [auditPage, setAuditPage] = useState(0)
  const [auditData, setAuditData] = useState<AdminPageResponse<AdminAuditLog> | null>(null)
  const [loadingAudit, setLoadingAudit] = useState(false)

  const handleApiError = useCallback(
    (error: unknown, fallbackMessage: string) => {
      if (error instanceof ApiError) {
        if (error.status === 401) {
          logout('Your session has expired. Please sign in again.')
          navigate('/login', { replace: true })
          return
        }
        setFeedback({ kind: 'error', message: error.message })
        return
      }
      setFeedback({ kind: 'error', message: fallbackMessage })
    },
    [logout, navigate],
  )

  const loadSummary = useCallback(async () => {
    if (!accessToken) return
    setLoadingSummary(true)
    setFeedback(null)
    try {
      const data = await adminApi.getDashboardSummary(accessToken)
      setSummary(data)
    } catch (error) {
      handleApiError(error, 'Failed to load admin dashboard summary.')
    } finally {
      setLoadingSummary(false)
    }
  }, [accessToken, handleApiError])

  const loadUsers = useCallback(async () => {
    if (!accessToken) return
    setLoadingUsers(true)
    try {
      const data = await adminApi.searchUsers(accessToken, {
        search: userSearch.trim() || undefined,
        role: userRoleFilter,
        status: userStatusFilter,
        page: userPage,
        size: 12,
      })
      setUsersData(data)
    } catch (error) {
      handleApiError(error, 'Failed to load users.')
    } finally {
      setLoadingUsers(false)
    }
  }, [accessToken, userSearch, userRoleFilter, userStatusFilter, userPage, handleApiError])

  const loadProviders = useCallback(async () => {
    if (!accessToken) return
    setLoadingProviders(true)
    try {
      const data = await adminApi.searchProviders(accessToken, {
        search: providerSearch.trim() || undefined,
        providerType: providerTypeFilter,
        verificationStatus: providerStatusFilter,
        page: providerPage,
        size: 12,
      })
      setProvidersData(data)
    } catch (error) {
      handleApiError(error, 'Failed to load provider profiles.')
    } finally {
      setLoadingProviders(false)
    }
  }, [
    accessToken,
    providerSearch,
    providerTypeFilter,
    providerStatusFilter,
    providerPage,
    handleApiError,
  ])

  const loadListings = useCallback(async () => {
    if (!accessToken) return
    setLoadingListings(true)
    try {
      const [data, cats] = await Promise.all([
        adminApi.searchListings(accessToken, {
          search: listingSearch.trim() || undefined,
          categoryId:
            listingCategoryFilter !== 'ALL' ? Number(listingCategoryFilter) : undefined,
          status: listingStatusFilter,
          page: listingPage,
          size: 12,
        }),
        categories.length === 0
          ? catalogueApi.listCategories(accessToken).catch(() => [] as ItemCategory[])
          : Promise.resolve(categories),
      ])
      setListingsData(data)
      if (categories.length === 0 && cats.length > 0) {
        setCategories(cats)
      }
    } catch (error) {
      handleApiError(error, 'Failed to load listings.')
    } finally {
      setLoadingListings(false)
    }
  }, [
    accessToken,
    listingSearch,
    listingCategoryFilter,
    listingStatusFilter,
    listingPage,
    categories,
    handleApiError,
  ])

  const loadReservations = useCallback(async () => {
    if (!accessToken) return
    setLoadingReservations(true)
    try {
      const data = await adminApi.searchReservations(accessToken, {
        search: reservationSearch.trim() || undefined,
        status: reservationStatusFilter,
        fromDate: reservationFromDate || undefined,
        toDate: reservationToDate || undefined,
        page: reservationPage,
        size: 12,
      })
      setReservationsData(data)
    } catch (error) {
      handleApiError(error, 'Failed to load reservations.')
    } finally {
      setLoadingReservations(false)
    }
  }, [
    accessToken,
    reservationSearch,
    reservationStatusFilter,
    reservationFromDate,
    reservationToDate,
    reservationPage,
    handleApiError,
  ])

  const loadPayments = useCallback(async () => {
    if (!accessToken) return
    setLoadingPayments(true)
    try {
      const data = await adminApi.searchPayments(accessToken, {
        search: paymentSearch.trim() || undefined,
        status: paymentStatusFilter,
        paymentMethod: paymentMethodFilter,
        fromDate: paymentFromDate || undefined,
        toDate: paymentToDate || undefined,
        page: paymentPage,
        size: 12,
      })
      setPaymentsData(data)
    } catch (error) {
      handleApiError(error, 'Failed to load payment transactions.')
    } finally {
      setLoadingPayments(false)
    }
  }, [
    accessToken,
    paymentSearch,
    paymentStatusFilter,
    paymentMethodFilter,
    paymentFromDate,
    paymentToDate,
    paymentPage,
    handleApiError,
  ])

  const loadAuditLogs = useCallback(async () => {
    if (!accessToken) return
    setLoadingAudit(true)
    try {
      const data = await adminApi.searchAuditLogs(accessToken, {
        actionType: auditActionFilter,
        targetEntityType: auditEntityFilter,
        fromDate: auditFromDate || undefined,
        toDate: auditToDate || undefined,
        page: auditPage,
        size: 15,
      })
      setAuditData(data)
    } catch (error) {
      handleApiError(error, 'Failed to load admin audit logs.')
    } finally {
      setLoadingAudit(false)
    }
  }, [
    accessToken,
    auditActionFilter,
    auditEntityFilter,
    auditFromDate,
    auditToDate,
    auditPage,
    handleApiError,
  ])

  useEffect(() => {
    setFeedback(null)
    if (section === 'dashboard') {
      void loadSummary()
    } else if (section === 'users') {
      void loadUsers()
    } else if (section === 'providers') {
      void loadProviders()
    } else if (section === 'listings') {
      void loadListings()
    } else if (section === 'reservations') {
      void loadReservations()
    } else if (section === 'payments') {
      void loadPayments()
    } else if (section === 'audit') {
      void loadAuditLogs()
    }
  }, [
    section,
    loadSummary,
    loadUsers,
    loadProviders,
    loadListings,
    loadReservations,
    loadPayments,
    loadAuditLogs,
  ])

  const openUserDetail = async (userId: string) => {
    if (!accessToken) return
    setFeedback(null)
    setUserActionReason('')
    try {
      const detail = await adminApi.getUserDetail(accessToken, userId)
      setSelectedUser(detail)
    } catch (error) {
      handleApiError(error, 'Failed to load user details.')
    }
  }

  const openProviderDetail = async (providerId: string) => {
    if (!accessToken) return
    setFeedback(null)
    setProviderActionReason('')
    try {
      const detail = await adminApi.getProviderDetail(accessToken, providerId)
      setSelectedProvider(detail)
    } catch (error) {
      handleApiError(error, 'Failed to load provider details.')
    }
  }

  const openListingDetail = async (listingId: string) => {
    if (!accessToken) return
    setFeedback(null)
    setListingActionReason('')
    try {
      const detail = await adminApi.getListingDetail(accessToken, listingId)
      setSelectedListing(detail)
    } catch (error) {
      handleApiError(error, 'Failed to load listing details.')
    }
  }

  const openReservationDetail = async (reservationId: string) => {
    if (!accessToken) return
    setFeedback(null)
    try {
      const detail = await adminApi.getReservationDetail(accessToken, reservationId)
      setSelectedReservation(detail)
    } catch (error) {
      handleApiError(error, 'Failed to load reservation details.')
    }
  }

  const openPaymentDetail = async (paymentId: string) => {
    if (!accessToken) return
    setFeedback(null)
    try {
      const detail = await adminApi.getPaymentDetail(accessToken, paymentId)
      setSelectedPayment(detail)
    } catch (error) {
      handleApiError(error, 'Failed to load payment transaction details.')
    }
  }

  const executeConfirmedAction = async () => {
    if (!accessToken || !confirmAction) return
    setConfirming(true)
    setFeedback(null)
    try {
      switch (confirmAction.type) {
        case 'disable-user': {
          const updated = await adminApi.updateUserStatus(
            accessToken,
            confirmAction.user.id,
            'DISABLED',
            confirmAction.reason,
          )
          setSelectedUser(updated)
          setUserActionReason('')
          setFeedback({
            kind: 'success',
            message: `Disabled account for ${updated.fullName}. Historical records remain preserved.`,
          })
          await loadUsers()
          break
        }
        case 'reactivate-user': {
          const updated = await adminApi.updateUserStatus(
            accessToken,
            confirmAction.user.id,
            'ACTIVE',
            confirmAction.reason,
          )
          setSelectedUser(updated)
          setUserActionReason('')
          setFeedback({
            kind: 'success',
            message: `Reactivated account for ${updated.fullName}.`,
          })
          await loadUsers()
          break
        }
        case 'approve-provider': {
          const updated = await adminApi.approveProvider(
            accessToken,
            confirmAction.provider.id,
            confirmAction.reason,
          )
          setSelectedProvider(updated)
          setProviderActionReason('')
          setFeedback({
            kind: 'success',
            message: `Approved provider "${updated.displayName}".`,
          })
          await loadProviders()
          break
        }
        case 'reject-provider': {
          const updated = await adminApi.rejectProvider(
            accessToken,
            confirmAction.provider.id,
            confirmAction.reason,
          )
          setSelectedProvider(updated)
          setProviderActionReason('')
          setFeedback({
            kind: 'success',
            message: `Rejected provider "${updated.displayName}".`,
          })
          await loadProviders()
          break
        }
        case 'deactivate-listing': {
          const updated = await adminApi.deactivateListing(
            accessToken,
            confirmAction.listing.id,
            confirmAction.reason,
          )
          setSelectedListing(updated)
          setListingActionReason('')
          setFeedback({
            kind: 'success',
            message: `Deactivated listing "${updated.name}". It is now hidden from the marketplace.`,
          })
          await loadListings()
          break
        }
        case 'reactivate-listing': {
          const updated = await adminApi.reactivateListing(
            accessToken,
            confirmAction.listing.id,
            confirmAction.reason,
          )
          setSelectedListing(updated)
          setListingActionReason('')
          setFeedback({
            kind: 'success',
            message: `Reactivated listing "${updated.name}" to UNPUBLISHED status.`,
          })
          await loadListings()
          break
        }
      }
      setConfirmAction(null)
    } catch (error) {
      setConfirmAction(null)
      handleApiError(error, 'Failed to apply administrative action.')
    } finally {
      setConfirming(false)
    }
  }

  return (
    <section className="admin-portal">
      <div className="dashboard-card admin-header-card">
        <div className="dashboard-header">
          <div>
            <p className="eyebrow">Platform Administration</p>
            <h1>Admin Dashboard</h1>
            <p className="subtitle">
              Manage users, review provider onboarding, moderate listings, and monitor reservations,
              payments, and administrative audit logs.
            </p>
          </div>
        </div>

        <nav className="admin-subnav" aria-label="Admin management sections">
          {ADMIN_TABS.map((tab) => (
            <NavLink
              key={tab.section}
              to={tab.to}
              end={tab.section === 'dashboard'}
              className={({ isActive }) => `admin-tab${isActive ? ' active' : ''}`}
            >
              {tab.label}
            </NavLink>
          ))}
        </nav>

        {feedback && (
          <div
            className={`alert ${feedback.kind === 'error' ? 'alert-error' : 'alert-success'}`}
            role="alert"
          >
            {feedback.message}
          </div>
        )}
      </div>

      {/* SECTION 1: DASHBOARD SUMMARY */}
      {section === 'dashboard' && (
        <div className="admin-section">
          {loadingSummary && !summary ? (
            <div className="dashboard-card">
              <p className="field-hint">Loading operational platform summary...</p>
            </div>
          ) : !summary ? (
            <div className="dashboard-card">
              <p className="field-hint">Summary data is currently unavailable.</p>
              <button type="button" className="btn btn-primary btn-sm" onClick={() => void loadSummary()}>
                Retry
              </button>
            </div>
          ) : (
            <>
              <div className="admin-metrics-grid">
                <div className="admin-metric-card">
                  <span className="admin-metric-label">Total Users</span>
                  <strong className="admin-metric-value">{summary.totalUsers}</strong>
                  <span className="field-hint">
                    {summary.activeUsers} active · {summary.disabledUsers} disabled
                  </span>
                </div>
                <div className="admin-metric-card">
                  <span className="admin-metric-label">Pending Provider Approvals</span>
                  <strong className="admin-metric-value">{summary.pendingProviders}</strong>
                  <span className="field-hint">
                    {summary.approvedProviders} approved · {summary.totalProviders} total
                  </span>
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={() => {
                      setProviderStatusFilter('PENDING')
                      setProviderPage(0)
                      navigate('/admin/providers')
                    }}
                  >
                    Review Pending
                  </button>
                </div>
                <div className="admin-metric-card">
                  <span className="admin-metric-label">Marketplace Listings</span>
                  <strong className="admin-metric-value">{summary.totalListings}</strong>
                  <span className="field-hint">
                    {summary.publishedListings} published · {summary.deactivatedListings}{' '}
                    deactivated
                  </span>
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={() => navigate('/admin/listings')}
                  >
                    Moderate Listings
                  </button>
                </div>
                <div className="admin-metric-card">
                  <span className="admin-metric-label">Total Reservations</span>
                  <strong className="admin-metric-value">{summary.totalReservations}</strong>
                  <span className="field-hint">Read-only operational overview</span>
                </div>
                <div className="admin-metric-card">
                  <span className="admin-metric-label">Payment Transactions</span>
                  <strong className="admin-metric-value">{summary.totalPaymentTransactions}</strong>
                  <span className="field-hint">
                    {summary.paymentsByStatus.SUCCEEDED ?? 0} succeeded ·{' '}
                    {summary.paymentsByStatus.PENDING ?? 0} pending
                  </span>
                </div>
              </div>

              <div className="admin-charts-grid">
                <DistributionChart
                  title="Users by Role"
                  entries={Object.entries(summary.usersByRole).map(([role, count]) => ({
                    label: ROLE_METADATA[role as RoleCode]?.label ?? role,
                    count,
                  }))}
                />
                <DistributionChart
                  title="Provider Verification Status"
                  entries={[
                    { label: 'Pending Review', count: summary.pendingProviders },
                    { label: 'Approved', count: summary.approvedProviders },
                    { label: 'Rejected', count: summary.rejectedProviders },
                    { label: 'Not Required', count: summary.notRequiredProviders },
                  ]}
                />
                <DistributionChart
                  title="Reservations by Status"
                  entries={Object.entries(summary.reservationsByStatus).map(([st, count]) => ({
                    label:
                      RESERVATION_STATUS_LABELS[st as keyof typeof RESERVATION_STATUS_LABELS] ?? st,
                    count,
                  }))}
                />
                <DistributionChart
                  title="Payments by Status"
                  entries={Object.entries(summary.paymentsByStatus).map(([st, count]) => ({
                    label: PAYMENT_STATUS_LABELS[st as PaymentStatus] ?? st,
                    count,
                  }))}
                />
              </div>

              <div className="dashboard-card">
                <div className="dashboard-header">
                  <h2>Recent Administrative Actions</h2>
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={() => navigate('/admin/audit-logs')}
                  >
                    View Full Audit Log
                  </button>
                </div>
                {summary.recentAuditLogs.length === 0 ? (
                  <p className="field-hint">No administrative actions have been recorded yet.</p>
                ) : (
                  <div className="admin-table-wrap">
                    <table className="admin-table">
                      <thead>
                        <tr>
                          <th>Timestamp</th>
                          <th>Admin</th>
                          <th>Action</th>
                          <th>Summary</th>
                        </tr>
                      </thead>
                      <tbody>
                        {summary.recentAuditLogs.map((log) => (
                          <tr key={log.id}>
                            <td>{formatDateTime(log.createdAt)}</td>
                            <td>{log.adminName}</td>
                            <td>
                              <span className="status-pill">
                                {ADMIN_ACTION_LABELS[log.actionType] ?? log.actionType}
                              </span>
                            </td>
                            <td>{log.summary}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </div>
            </>
          )}
        </div>
      )}

      {/* SECTION 2: USER MANAGEMENT */}
      {section === 'users' && (
        <div className="admin-workspace">
          <div className="dashboard-card">
            <h2>User Management</h2>
            <div className="admin-filters">
              <input
                type="search"
                className="input"
                aria-label="Search users"
                placeholder="Search name or email..."
                value={userSearch}
                onChange={(e) => {
                  setUserSearch(e.target.value)
                  setUserPage(0)
                }}
              />
              <select
                className="input"
                aria-label="Filter users by role"
                value={userRoleFilter}
                onChange={(e) => {
                  setUserRoleFilter(e.target.value as 'ALL' | RoleCode)
                  setUserPage(0)
                }}
              >
                <option value="ALL">All roles</option>
                <option value="CUSTOMER">Customer</option>
                <option value="SHOP_OWNER">Shop Owner</option>
                <option value="INDIVIDUAL_LENDER">Individual Lender</option>
                <option value="RELOCATION_SELLER">Relocation Seller</option>
                <option value="ADMIN">Admin</option>
              </select>
              <select
                className="input"
                aria-label="Filter users by status"
                value={userStatusFilter}
                onChange={(e) => {
                  setUserStatusFilter(e.target.value as 'ALL' | 'ACTIVE' | 'DISABLED')
                  setUserPage(0)
                }}
              >
                <option value="ALL">All statuses</option>
                <option value="ACTIVE">Active</option>
                <option value="DISABLED">Disabled</option>
              </select>
            </div>

            {loadingUsers ? (
              <p className="field-hint">Loading users...</p>
            ) : !usersData || usersData.items.length === 0 ? (
              <p className="field-hint">No users match the selected filters.</p>
            ) : (
              <>
                <div className="admin-table-wrap">
                  <table className="admin-table">
                    <thead>
                      <tr>
                        <th>Name</th>
                        <th>Email</th>
                        <th>Roles</th>
                        <th>Status</th>
                        <th>Action</th>
                      </tr>
                    </thead>
                    <tbody>
                      {usersData.items.map((u) => (
                        <tr
                          key={u.id}
                          className={selectedUser?.id === u.id ? 'admin-row-selected' : ''}
                        >
                          <td>{u.fullName}</td>
                          <td>{u.email}</td>
                          <td>{u.roles.map((r) => ROLE_METADATA[r]?.label ?? r).join(', ')}</td>
                          <td>
                            <span className={accountStatusPillClass(u.accountStatus)}>
                              {u.accountStatus}
                            </span>
                          </td>
                          <td>
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              onClick={() => void openUserDetail(u.id)}
                            >
                              Inspect
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                <PaginationBar
                  page={usersData.page}
                  totalPages={usersData.totalPages}
                  totalElements={usersData.totalElements}
                  hasPrevious={usersData.hasPrevious}
                  hasNext={usersData.hasNext}
                  onPageChange={setUserPage}
                />
              </>
            )}
          </div>

          <div className="dashboard-card">
            <h2>User Details</h2>
            {!selectedUser ? (
              <p className="field-hint">Select a user from the table to inspect account details.</p>
            ) : (
              <div className="admin-detail-stack">
                <div className="detail-row">
                  <span>Full Name</span>
                  <strong>{selectedUser.fullName}</strong>
                </div>
                <div className="detail-row">
                  <span>Email</span>
                  <strong>{selectedUser.email}</strong>
                </div>
                <div className="detail-row">
                  <span>Phone</span>
                  <strong>{selectedUser.phoneNumber ?? 'Not provided'}</strong>
                </div>
                <div className="detail-row">
                  <span>Account Status</span>
                  <span className={accountStatusPillClass(selectedUser.accountStatus)}>
                    {selectedUser.accountStatus}
                  </span>
                </div>
                <div className="detail-row">
                  <span>Roles</span>
                  <strong>
                    {selectedUser.roles.map((r) => ROLE_METADATA[r]?.label ?? r).join(', ')}
                  </strong>
                </div>
                <div className="detail-row">
                  <span>Historical Reservations</span>
                  <strong>{selectedUser.reservationCount}</strong>
                </div>
                <div className="detail-row">
                  <span>Historical Payments</span>
                  <strong>{selectedUser.paymentTransactionCount}</strong>
                </div>
                <div className="detail-row">
                  <span>Created At</span>
                  <strong>{formatDateTime(selectedUser.createdAt)}</strong>
                </div>

                {selectedUser.providerProfiles.length > 0 && (
                  <div>
                    <h3>Linked Provider Profiles</h3>
                    <ul className="admin-compact-list">
                      {selectedUser.providerProfiles.map((p) => (
                        <li key={p.id}>
                          <strong>{p.displayName}</strong> ({PROVIDER_TYPE_LABELS[p.providerType]}) —{' '}
                          {VERIFICATION_LABELS[p.verificationStatus]}
                        </li>
                      ))}
                    </ul>
                  </div>
                )}

                {selectedUser.id === currentUser?.id ? (
                  <p className="field-hint">
                    You cannot disable your own active administrator account.
                  </p>
                ) : (
                  <div className="admin-action-box">
                    <label htmlFor="user-action-reason" className="field-label">
                      {selectedUser.accountStatus === 'ACTIVE'
                        ? 'Reason for disabling account (required)'
                        : 'Reason for reactivating account (optional)'}
                    </label>
                    <textarea
                      id="user-action-reason"
                      className="input"
                      rows={2}
                      value={userActionReason}
                      onChange={(e) => setUserActionReason(e.target.value)}
                      placeholder="Enter audit note..."
                    />
                    {selectedUser.accountStatus === 'ACTIVE' ? (
                      <button
                        type="button"
                        className="btn btn-danger btn-sm"
                        onClick={() => {
                          if (!userActionReason.trim()) {
                            setFeedback({
                              kind: 'error',
                              message: 'Please provide a reason before disabling this account.',
                            })
                            return
                          }
                          setConfirmAction({
                            type: 'disable-user',
                            user: selectedUser,
                            reason: userActionReason.trim(),
                          })
                        }}
                      >
                        Disable Account
                      </button>
                    ) : (
                      <button
                        type="button"
                        className="btn btn-primary btn-sm"
                        onClick={() =>
                          setConfirmAction({
                            type: 'reactivate-user',
                            user: selectedUser,
                            reason: userActionReason.trim(),
                          })
                        }
                      >
                        Reactivate Account
                      </button>
                    )}
                  </div>
                )}
              </div>
            )}
          </div>
        </div>
      )}

      {/* SECTION 3: PROVIDER VERIFICATION */}
      {section === 'providers' && (
        <div className="admin-workspace">
          <div className="dashboard-card">
            <h2>Provider Verification & Onboarding</h2>
            <div className="admin-filters">
              <input
                type="search"
                className="input"
                aria-label="Search providers"
                placeholder="Search display name, owner, or city..."
                value={providerSearch}
                onChange={(e) => {
                  setProviderSearch(e.target.value)
                  setProviderPage(0)
                }}
              />
              <select
                className="input"
                aria-label="Filter providers by type"
                value={providerTypeFilter}
                onChange={(e) => {
                  setProviderTypeFilter(e.target.value as 'ALL' | ProviderType)
                  setProviderPage(0)
                }}
              >
                <option value="ALL">All provider types</option>
                <option value="SHOP_OWNER">Shop Owner</option>
                <option value="INDIVIDUAL_LENDER">Individual Lender</option>
                <option value="RELOCATION_SELLER">Relocation Seller</option>
              </select>
              <select
                className="input"
                aria-label="Filter providers by verification status"
                value={providerStatusFilter}
                onChange={(e) => {
                  setProviderStatusFilter(e.target.value as 'ALL' | VerificationStatus)
                  setProviderPage(0)
                }}
              >
                <option value="ALL">All verification statuses</option>
                <option value="PENDING">Pending Review</option>
                <option value="APPROVED">Approved</option>
                <option value="REJECTED">Rejected</option>
                <option value="NOT_REQUIRED">Not Required</option>
              </select>
            </div>

            {loadingProviders ? (
              <p className="field-hint">Loading provider profiles...</p>
            ) : !providersData || providersData.items.length === 0 ? (
              <p className="field-hint">No provider profiles match the selected filters.</p>
            ) : (
              <>
                <div className="admin-table-wrap">
                  <table className="admin-table">
                    <thead>
                      <tr>
                        <th>Display Name</th>
                        <th>Type</th>
                        <th>Owner</th>
                        <th>Status</th>
                        <th>Action</th>
                      </tr>
                    </thead>
                    <tbody>
                      {providersData.items.map((p) => (
                        <tr
                          key={p.id}
                          className={selectedProvider?.id === p.id ? 'admin-row-selected' : ''}
                        >
                          <td>{p.displayName}</td>
                          <td>{PROVIDER_TYPE_LABELS[p.providerType]}</td>
                          <td>{p.ownerFullName}</td>
                          <td>
                            <span className={verificationPillClass(p.verificationStatus)}>
                              {VERIFICATION_LABELS[p.verificationStatus]}
                            </span>
                          </td>
                          <td>
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              onClick={() => void openProviderDetail(p.id)}
                            >
                              Review
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                <PaginationBar
                  page={providersData.page}
                  totalPages={providersData.totalPages}
                  totalElements={providersData.totalElements}
                  hasPrevious={providersData.hasPrevious}
                  hasNext={providersData.hasNext}
                  onPageChange={setProviderPage}
                />
              </>
            )}
          </div>

          <div className="dashboard-card">
            <h2>Provider Review Details</h2>
            {!selectedProvider ? (
              <p className="field-hint">Select a provider profile to review verification details.</p>
            ) : (
              <div className="admin-detail-stack">
                <div className="detail-row">
                  <span>Display Name</span>
                  <strong>{selectedProvider.displayName}</strong>
                </div>
                <div className="detail-row">
                  <span>Provider Type</span>
                  <strong>{PROVIDER_TYPE_LABELS[selectedProvider.providerType]}</strong>
                </div>
                <div className="detail-row">
                  <span>Verification Status</span>
                  <span className={verificationPillClass(selectedProvider.verificationStatus)}>
                    {VERIFICATION_LABELS[selectedProvider.verificationStatus]}
                  </span>
                </div>
                <div className="detail-row">
                  <span>Account Owner</span>
                  <strong>
                    {selectedProvider.ownerFullName} ({selectedProvider.ownerEmail})
                  </strong>
                </div>
                <div className="detail-row">
                  <span>Contact</span>
                  <strong>
                    {selectedProvider.contactEmail} · {selectedProvider.contactPhone}
                  </strong>
                </div>
                <div className="detail-row">
                  <span>Location</span>
                  <strong>
                    {selectedProvider.addressLine}, {selectedProvider.city},{' '}
                    {selectedProvider.district}
                  </strong>
                </div>
                {selectedProvider.nicNumber && (
                  <div className="detail-row">
                    <span>NIC Number</span>
                    <strong>{selectedProvider.nicNumber}</strong>
                  </div>
                )}
                <div className="detail-row">
                  <span>Registered Shops</span>
                  <strong>{selectedProvider.shopCount}</strong>
                </div>
                {selectedProvider.description && (
                  <div className="detail-row">
                    <span>Description</span>
                    <strong>{selectedProvider.description}</strong>
                  </div>
                )}
                {selectedProvider.verificationNote && (
                  <div className="detail-row">
                    <span>Verification Note</span>
                    <strong>{selectedProvider.verificationNote}</strong>
                  </div>
                )}
                {selectedProvider.verifiedAt && (
                  <div className="detail-row">
                    <span>Last Reviewed</span>
                    <strong>
                      {formatDateTime(selectedProvider.verifiedAt)}
                      {selectedProvider.verifiedByName
                        ? ` by ${selectedProvider.verifiedByName}`
                        : ''}
                    </strong>
                  </div>
                )}

                {selectedProvider.verificationStatus === 'NOT_REQUIRED' ? (
                  <p className="field-hint">
                    Admin approval is not required for Relocation Sellers under platform rules.
                  </p>
                ) : selectedProvider.reviewable ? (
                  <div className="admin-action-box">
                    <label htmlFor="provider-action-reason" className="field-label">
                      Verification note (required for rejection, optional for approval)
                    </label>
                    <textarea
                      id="provider-action-reason"
                      className="input"
                      rows={2}
                      value={providerActionReason}
                      onChange={(e) => setProviderActionReason(e.target.value)}
                      placeholder="Add verification decision note..."
                    />
                    <div className="action-row">
                      <button
                        type="button"
                        className="btn btn-primary btn-sm"
                        onClick={() =>
                          setConfirmAction({
                            type: 'approve-provider',
                            provider: selectedProvider,
                            reason: providerActionReason.trim(),
                          })
                        }
                      >
                        Approve Provider
                      </button>
                      <button
                        type="button"
                        className="btn btn-danger btn-sm"
                        onClick={() => {
                          if (!providerActionReason.trim()) {
                            setFeedback({
                              kind: 'error',
                              message: 'Please provide a rejection reason before rejecting.',
                            })
                            return
                          }
                          setConfirmAction({
                            type: 'reject-provider',
                            provider: selectedProvider,
                            reason: providerActionReason.trim(),
                          })
                        }}
                      >
                        Reject Provider
                      </button>
                    </div>
                  </div>
                ) : (
                  <p className="field-hint">
                    This provider profile has already been processed (
                    {VERIFICATION_LABELS[selectedProvider.verificationStatus]}).
                  </p>
                )}
              </div>
            )}
          </div>
        </div>
      )}

      {/* SECTION 4: LISTING MODERATION */}
      {section === 'listings' && (
        <div className="admin-workspace">
          <div className="dashboard-card">
            <h2>Listing Moderation</h2>
            <div className="admin-filters">
              <input
                type="search"
                className="input"
                aria-label="Search listings"
                placeholder="Search item, provider, or shop..."
                value={listingSearch}
                onChange={(e) => {
                  setListingSearch(e.target.value)
                  setListingPage(0)
                }}
              />
              <select
                className="input"
                aria-label="Filter listings by category"
                value={listingCategoryFilter}
                onChange={(e) => {
                  setListingCategoryFilter(e.target.value)
                  setListingPage(0)
                }}
              >
                <option value="ALL">All categories</option>
                {categories.map((cat) => (
                  <option key={cat.id} value={String(cat.id)}>
                    {cat.name}
                  </option>
                ))}
              </select>
              <select
                className="input"
                aria-label="Filter listings by status"
                value={listingStatusFilter}
                onChange={(e) => {
                  setListingStatusFilter(e.target.value as 'ALL' | ListingStatus)
                  setListingPage(0)
                }}
              >
                <option value="ALL">All statuses</option>
                <option value="PUBLISHED">Published</option>
                <option value="DRAFT">Draft</option>
                <option value="UNPUBLISHED">Unpublished</option>
                <option value="DEACTIVATED">Deactivated (Admin)</option>
              </select>
            </div>

            {loadingListings ? (
              <p className="field-hint">Loading listings...</p>
            ) : !listingsData || listingsData.items.length === 0 ? (
              <p className="field-hint">No rental listings match the selected filters.</p>
            ) : (
              <>
                <div className="admin-table-wrap">
                  <table className="admin-table">
                    <thead>
                      <tr>
                        <th>Item</th>
                        <th>Provider</th>
                        <th>Rate</th>
                        <th>Status</th>
                        <th>Action</th>
                      </tr>
                    </thead>
                    <tbody>
                      {listingsData.items.map((item) => (
                        <tr
                          key={item.id}
                          className={selectedListing?.id === item.id ? 'admin-row-selected' : ''}
                        >
                          <td>
                            <strong>{item.name}</strong>
                            <div className="field-hint">{item.categoryName}</div>
                          </td>
                          <td>{item.shopName ?? item.providerDisplayName}</td>
                          <td>
                            {formatCurrency(item.rentalRate)}/{RENTAL_RATE_UNIT_SHORT[item.rentalRateUnit]}
                          </td>
                          <td>
                            <span className={listingStatusPillClass(item.listingStatus)}>
                              {LISTING_STATUS_LABELS[item.listingStatus]}
                            </span>
                          </td>
                          <td>
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              onClick={() => void openListingDetail(item.id)}
                            >
                              Inspect
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                <PaginationBar
                  page={listingsData.page}
                  totalPages={listingsData.totalPages}
                  totalElements={listingsData.totalElements}
                  hasPrevious={listingsData.hasPrevious}
                  hasNext={listingsData.hasNext}
                  onPageChange={setListingPage}
                />
              </>
            )}
          </div>

          <div className="dashboard-card">
            <h2>Listing Details & Moderation</h2>
            {!selectedListing ? (
              <p className="field-hint">Select a listing to inspect details or moderate visibility.</p>
            ) : (
              <div className="admin-detail-stack">
                <div className="detail-row">
                  <span>Item Name</span>
                  <strong>{selectedListing.name}</strong>
                </div>
                <div className="detail-row">
                  <span>Status</span>
                  <span className={listingStatusPillClass(selectedListing.listingStatus)}>
                    {LISTING_STATUS_LABELS[selectedListing.listingStatus]}
                  </span>
                </div>
                <div className="detail-row">
                  <span>Provider</span>
                  <strong>
                    {selectedListing.providerDisplayName} ({selectedListing.ownerEmail})
                  </strong>
                </div>
                <div className="detail-row">
                  <span>Category & Rate</span>
                  <strong>
                    {selectedListing.categoryName} · {formatCurrency(selectedListing.rentalRate)}/
                    {RENTAL_RATE_UNIT_SHORT[selectedListing.rentalRateUnit]}
                  </strong>
                </div>
                <div className="detail-row">
                  <span>Deposit & Qty</span>
                  <strong>
                    {formatCurrency(selectedListing.refundableDeposit)} · Qty{' '}
                    {selectedListing.totalQuantity}
                  </strong>
                </div>
                <p className="field-hint">{selectedListing.description}</p>

                {selectedListing.moderationReason && (
                  <div className="alert alert-error">
                    <strong>Moderation note:</strong> {selectedListing.moderationReason}
                    {selectedListing.moderatedByName ? ` (${selectedListing.moderatedByName})` : ''}
                  </div>
                )}

                {selectedListing.images.length > 0 && (
                  <div className="admin-image-strip">
                    {selectedListing.images.map((img) => (
                      <img
                        key={img.id}
                        src={img.accessUrl}
                        alt={img.originalFilename}
                        className="relocation-preview-img"
                      />
                    ))}
                  </div>
                )}

                <div className="admin-action-box">
                  <label htmlFor="listing-action-reason" className="field-label">
                    {selectedListing.listingStatus !== 'DEACTIVATED'
                      ? 'Moderation reason for deactivation (required)'
                      : 'Note for reactivation to UNPUBLISHED (optional)'}
                  </label>
                  <textarea
                    id="listing-action-reason"
                    className="input"
                    rows={2}
                    value={listingActionReason}
                    onChange={(e) => setListingActionReason(e.target.value)}
                    placeholder="Enter moderation reason..."
                  />
                  {selectedListing.listingStatus !== 'DEACTIVATED' ? (
                    <button
                      type="button"
                      className="btn btn-danger btn-sm"
                      onClick={() => {
                        if (!listingActionReason.trim()) {
                          setFeedback({
                            kind: 'error',
                            message: 'Please provide a moderation reason before deactivating.',
                          })
                          return
                        }
                        setConfirmAction({
                          type: 'deactivate-listing',
                          listing: selectedListing,
                          reason: listingActionReason.trim(),
                        })
                      }}
                    >
                      Deactivate Listing
                    </button>
                  ) : (
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      onClick={() =>
                        setConfirmAction({
                          type: 'reactivate-listing',
                          listing: selectedListing,
                          reason: listingActionReason.trim(),
                        })
                      }
                    >
                      Reactivate to Unpublished
                    </button>
                  )}
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      {/* SECTION 5: RESERVATIONS OVERVIEW (READ-ONLY) */}
      {section === 'reservations' && (
        <div className="admin-workspace">
          <div className="dashboard-card">
            <h2>Reservations Overview (Read-Only)</h2>
            <div className="admin-filters">
              <input
                type="search"
                className="input"
                aria-label="Search reservations"
                placeholder="Search reference, customer, or provider..."
                value={reservationSearch}
                onChange={(e) => {
                  setReservationSearch(e.target.value)
                  setReservationPage(0)
                }}
              />
              <select
                className="input"
                aria-label="Filter reservations by status"
                value={reservationStatusFilter}
                onChange={(e) => {
                  setReservationStatusFilter(e.target.value)
                  setReservationPage(0)
                }}
              >
                {RESERVATION_STATUS_FILTER_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
              <input
                type="date"
                className="input"
                aria-label="Reservation start from date"
                value={reservationFromDate}
                onChange={(e) => {
                  setReservationFromDate(e.target.value)
                  setReservationPage(0)
                }}
              />
              <input
                type="date"
                className="input"
                aria-label="Reservation start to date"
                value={reservationToDate}
                onChange={(e) => {
                  setReservationToDate(e.target.value)
                  setReservationPage(0)
                }}
              />
            </div>

            {loadingReservations ? (
              <p className="field-hint">Loading reservations...</p>
            ) : !reservationsData || reservationsData.items.length === 0 ? (
              <p className="field-hint">No reservations match the selected filters.</p>
            ) : (
              <>
                <div className="admin-table-wrap">
                  <table className="admin-table">
                    <thead>
                      <tr>
                        <th>Reference</th>
                        <th>Customer</th>
                        <th>Provider</th>
                        <th>Dates</th>
                        <th>Status</th>
                        <th>Action</th>
                      </tr>
                    </thead>
                    <tbody>
                      {reservationsData.items.map((r) => (
                        <tr
                          key={r.id}
                          className={selectedReservation?.id === r.id ? 'admin-row-selected' : ''}
                        >
                          <td>{r.reservationReference}</td>
                          <td>{r.customerName}</td>
                          <td>{r.shopName ?? r.providerDisplayName}</td>
                          <td>
                            {r.startDate} to {r.endDate}
                          </td>
                          <td>
                            <span className={reservationStatusPillClass(r.status)}>
                              {RESERVATION_STATUS_LABELS[r.status]}
                            </span>
                          </td>
                          <td>
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              onClick={() => void openReservationDetail(r.id)}
                            >
                              View
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                <PaginationBar
                  page={reservationsData.page}
                  totalPages={reservationsData.totalPages}
                  totalElements={reservationsData.totalElements}
                  hasPrevious={reservationsData.hasPrevious}
                  hasNext={reservationsData.hasNext}
                  onPageChange={setReservationPage}
                />
              </>
            )}
          </div>

          <div className="dashboard-card">
            <h2>Reservation Details</h2>
            {!selectedReservation ? (
              <p className="field-hint">Select a reservation to inspect its full history.</p>
            ) : (
              <div className="admin-detail-stack">
                <div className="detail-row">
                  <span>Reference</span>
                  <strong>{selectedReservation.reservationReference}</strong>
                </div>
                <div className="detail-row">
                  <span>Status</span>
                  <span className={reservationStatusPillClass(selectedReservation.status)}>
                    {RESERVATION_STATUS_LABELS[selectedReservation.status]}
                  </span>
                </div>
                <div className="detail-row">
                  <span>Customer</span>
                  <strong>{selectedReservation.customerName}</strong>
                </div>
                <div className="detail-row">
                  <span>Provider</span>
                  <strong>{selectedReservation.providerDisplayName}</strong>
                </div>
                <div className="detail-row">
                  <span>Period</span>
                  <strong>
                    {selectedReservation.startDate} to {selectedReservation.endDate} (
                    {selectedReservation.rentalDays} days)
                  </strong>
                </div>
                <div className="detail-row">
                  <span>Rental / Deposit</span>
                  <strong>
                    {formatCurrency(selectedReservation.totalRentalAmount)} /{' '}
                    {formatCurrency(selectedReservation.totalDepositAmount)}
                  </strong>
                </div>
                <div>
                  <h3>Reserved Items</h3>
                  <ul className="admin-compact-list">
                    {selectedReservation.items.map((line) => (
                      <li key={line.id}>
                        {line.itemName} × {line.quantity} — {formatCurrency(line.lineRentalTotal)}
                      </li>
                    ))}
                  </ul>
                </div>
                <div>
                  <h3>Status History</h3>
                  <ul className="admin-compact-list">
                    {selectedReservation.statusHistory.map((h) => (
                      <li key={h.id}>
                        {h.previousStatus ? `${h.previousStatus} → ` : ''}
                        <strong>{h.newStatus}</strong> by {h.changedByName} (
                        {formatDateTime(h.changedAt)}){h.note ? ` — ${h.note}` : ''}
                      </li>
                    ))}
                  </ul>
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      {/* SECTION 6: PAYMENTS OVERVIEW (READ-ONLY) */}
      {section === 'payments' && (
        <div className="admin-workspace">
          <div className="dashboard-card">
            <h2>Payment Transactions Overview (Read-Only)</h2>
            <div className="admin-filters">
              <input
                type="search"
                className="input"
                aria-label="Search payments"
                placeholder="Search reference, reservation, or customer..."
                value={paymentSearch}
                onChange={(e) => {
                  setPaymentSearch(e.target.value)
                  setPaymentPage(0)
                }}
              />
              <select
                className="input"
                aria-label="Filter payments by status"
                value={paymentStatusFilter}
                onChange={(e) => {
                  setPaymentStatusFilter(e.target.value as 'ALL' | PaymentStatus)
                  setPaymentPage(0)
                }}
              >
                <option value="ALL">All statuses</option>
                <option value="PENDING">Pending Verification</option>
                <option value="SUCCEEDED">Succeeded</option>
                <option value="FAILED">Failed</option>
                <option value="CANCELLED">Cancelled</option>
                <option value="CHARGED_BACK">Charged Back</option>
              </select>
              <select
                className="input"
                aria-label="Filter payments by method"
                value={paymentMethodFilter}
                onChange={(e) => {
                  setPaymentMethodFilter(e.target.value as 'ALL' | PaymentMethod)
                  setPaymentPage(0)
                }}
              >
                <option value="ALL">All methods</option>
                <option value="PAYHERE_ONLINE">PayHere Sandbox (Online)</option>
                <option value="PAY_AT_SHOP">Pay at Shop (Physical)</option>
              </select>
              <input
                type="date"
                className="input"
                aria-label="Payments from date"
                value={paymentFromDate}
                onChange={(e) => {
                  setPaymentFromDate(e.target.value)
                  setPaymentPage(0)
                }}
              />
              <input
                type="date"
                className="input"
                aria-label="Payments to date"
                value={paymentToDate}
                onChange={(e) => {
                  setPaymentToDate(e.target.value)
                  setPaymentPage(0)
                }}
              />
            </div>

            {loadingPayments ? (
              <p className="field-hint">Loading payment transactions...</p>
            ) : !paymentsData || paymentsData.items.length === 0 ? (
              <p className="field-hint">No payment transactions match the selected filters.</p>
            ) : (
              <>
                <div className="admin-table-wrap">
                  <table className="admin-table">
                    <thead>
                      <tr>
                        <th>Reference</th>
                        <th>Reservation</th>
                        <th>Method</th>
                        <th>Amount</th>
                        <th>Status</th>
                        <th>Action</th>
                      </tr>
                    </thead>
                    <tbody>
                      {paymentsData.items.map((tx) => (
                        <tr
                          key={tx.id}
                          className={selectedPayment?.id === tx.id ? 'admin-row-selected' : ''}
                        >
                          <td>{tx.internalReference}</td>
                          <td>{tx.reservationReference}</td>
                          <td>{PAYMENT_METHOD_LABELS[tx.paymentMethod]}</td>
                          <td>
                            {tx.currency} {tx.amount.toFixed(2)}
                          </td>
                          <td>
                            <span className={paymentStatusPillClass(tx.status)}>
                              {PAYMENT_STATUS_LABELS[tx.status]}
                            </span>
                          </td>
                          <td>
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              onClick={() => void openPaymentDetail(tx.id)}
                            >
                              View
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                <PaginationBar
                  page={paymentsData.page}
                  totalPages={paymentsData.totalPages}
                  totalElements={paymentsData.totalElements}
                  hasPrevious={paymentsData.hasPrevious}
                  hasNext={paymentsData.hasNext}
                  onPageChange={setPaymentPage}
                />
              </>
            )}
          </div>

          <div className="dashboard-card">
            <h2>Payment Transaction Details</h2>
            {!selectedPayment ? (
              <p className="field-hint">
                Select a payment transaction to inspect its read-only audit details.
              </p>
            ) : (
              <div className="admin-detail-stack">
                <div className="detail-row">
                  <span>Internal Reference</span>
                  <strong>{selectedPayment.internalReference}</strong>
                </div>
                <div className="detail-row">
                  <span>External Reference</span>
                  <strong>{selectedPayment.externalGatewayReference ?? '—'}</strong>
                </div>
                <div className="detail-row">
                  <span>Reservation</span>
                  <strong>{selectedPayment.reservationReference}</strong>
                </div>
                <div className="detail-row">
                  <span>Customer / Provider</span>
                  <strong>
                    {selectedPayment.customerName} → {selectedPayment.providerDisplayName}
                  </strong>
                </div>
                <div className="detail-row">
                  <span>Purpose & Method</span>
                  <strong>
                    {PAYMENT_PURPOSE_LABELS[selectedPayment.paymentPurpose]} ·{' '}
                    {PAYMENT_METHOD_LABELS[selectedPayment.paymentMethod]}
                  </strong>
                </div>
                <div className="detail-row">
                  <span>Amount & Status</span>
                  <span className={paymentStatusPillClass(selectedPayment.status)}>
                    {selectedPayment.currency} {selectedPayment.amount.toFixed(2)} —{' '}
                    {PAYMENT_STATUS_LABELS[selectedPayment.status]}
                  </span>
                </div>
                <div className="detail-row">
                  <span>Created / Succeeded</span>
                  <strong>
                    {formatDateTime(selectedPayment.createdAt)} /{' '}
                    {formatDateTime(selectedPayment.succeededAt)}
                  </strong>
                </div>
                {selectedPayment.physicalConfirmation && (
                  <div className="detail-row">
                    <span>Physical Confirmation</span>
                    <strong>
                      Confirmed by {selectedPayment.physicalConfirmation.confirmedByName} (Receipt:{' '}
                      {selectedPayment.physicalConfirmation.receiptReference ?? 'None'})
                    </strong>
                  </div>
                )}
                {selectedPayment.callbacks.length > 0 && (
                  <div>
                    <h3>Gateway Callbacks</h3>
                    <ul className="admin-compact-list">
                      {selectedPayment.callbacks.map((cb) => (
                        <li key={cb.id}>
                          {cb.processingStatus} (Signature:{' '}
                          {cb.signatureValid ? 'Valid' : 'Invalid'}) — {cb.processingResult}
                        </li>
                      ))}
                    </ul>
                  </div>
                )}
                <p className="field-hint">
                  Payment records are strictly read-only in the admin console to preserve financial
                  audit integrity.
                </p>
              </div>
            )}
          </div>
        </div>
      )}

      {/* SECTION 7: AUDIT LOGS */}
      {section === 'audit' && (
        <div className="dashboard-card">
          <h2>Administrative Audit Logs</h2>
          <div className="admin-filters">
            <select
              className="input"
              aria-label="Filter audit logs by action"
              value={auditActionFilter}
              onChange={(e) => {
                setAuditActionFilter(e.target.value as 'ALL' | AdminActionType)
                setAuditPage(0)
              }}
            >
              <option value="ALL">All actions</option>
              {(Object.keys(ADMIN_ACTION_LABELS) as AdminActionType[]).map((action) => (
                <option key={action} value={action}>
                  {ADMIN_ACTION_LABELS[action]}
                </option>
              ))}
            </select>
            <select
              className="input"
              aria-label="Filter audit logs by entity type"
              value={auditEntityFilter}
              onChange={(e) => {
                setAuditEntityFilter(e.target.value as 'ALL' | AdminTargetEntityType)
                setAuditPage(0)
              }}
            >
              <option value="ALL">All entity types</option>
              {(Object.keys(TARGET_ENTITY_LABELS) as AdminTargetEntityType[]).map((entity) => (
                <option key={entity} value={entity}>
                  {TARGET_ENTITY_LABELS[entity]}
                </option>
              ))}
            </select>
            <input
              type="date"
              className="input"
              aria-label="Audit logs from date"
              value={auditFromDate}
              onChange={(e) => {
                setAuditFromDate(e.target.value)
                setAuditPage(0)
              }}
            />
            <input
              type="date"
              className="input"
              aria-label="Audit logs to date"
              value={auditToDate}
              onChange={(e) => {
                setAuditToDate(e.target.value)
                setAuditPage(0)
              }}
            />
          </div>

          {loadingAudit ? (
            <p className="field-hint">Loading audit logs...</p>
          ) : !auditData || auditData.items.length === 0 ? (
            <p className="field-hint">No audit log entries match the selected filters.</p>
          ) : (
            <>
              <div className="admin-table-wrap">
                <table className="admin-table">
                  <thead>
                    <tr>
                      <th>Timestamp</th>
                      <th>Admin</th>
                      <th>Action</th>
                      <th>Target</th>
                      <th>Status Change</th>
                      <th>Reason / Summary</th>
                    </tr>
                  </thead>
                  <tbody>
                    {auditData.items.map((log) => (
                      <tr key={log.id}>
                        <td>{formatDateTime(log.createdAt)}</td>
                        <td>
                          <strong>{log.adminName}</strong>
                          <div className="field-hint">{log.adminEmail}</div>
                        </td>
                        <td>
                          <span className="status-pill">
                            {ADMIN_ACTION_LABELS[log.actionType] ?? log.actionType}
                          </span>
                        </td>
                        <td>
                          {TARGET_ENTITY_LABELS[log.targetEntityType] ?? log.targetEntityType}
                          <div className="field-hint">{log.targetEntityId.slice(0, 8)}…</div>
                        </td>
                        <td>
                          {log.previousStatus ?? '—'} → <strong>{log.newStatus ?? '—'}</strong>
                        </td>
                        <td>
                          <div>{log.summary}</div>
                          {log.reason && <div className="field-hint">Reason: {log.reason}</div>}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <PaginationBar
                page={auditData.page}
                totalPages={auditData.totalPages}
                totalElements={auditData.totalElements}
                hasPrevious={auditData.hasPrevious}
                hasNext={auditData.hasNext}
                onPageChange={setAuditPage}
              />
            </>
          )}
        </div>
      )}

      {confirmAction && (
        <ConfirmDialog
          title={
            confirmAction.type === 'disable-user'
              ? 'Disable User Account'
              : confirmAction.type === 'reactivate-user'
                ? 'Reactivate User Account'
                : confirmAction.type === 'approve-provider'
                  ? 'Approve Provider Profile'
                  : confirmAction.type === 'reject-provider'
                    ? 'Reject Provider Profile'
                    : confirmAction.type === 'deactivate-listing'
                      ? 'Deactivate Rental Listing'
                      : 'Reactivate Rental Listing'
          }
          message={
            confirmAction.type === 'disable-user'
              ? `Disable ${confirmAction.user.fullName} (${confirmAction.user.email})? They will be unable to sign in or call protected APIs, while all historical reservations and payments remain intact.`
              : confirmAction.type === 'reactivate-user'
                ? `Reactivate ${confirmAction.user.fullName} (${confirmAction.user.email}) so they can access Lendivo again?`
                : confirmAction.type === 'approve-provider'
                  ? `Approve "${confirmAction.provider.displayName}" as a verified ${PROVIDER_TYPE_LABELS[confirmAction.provider.providerType]}?`
                  : confirmAction.type === 'reject-provider'
                    ? `Reject "${confirmAction.provider.displayName}" with reason: "${confirmAction.reason}"?`
                    : confirmAction.type === 'deactivate-listing'
                      ? `Deactivate "${confirmAction.listing.name}"? It will be immediately removed from public marketplace discovery and providers will be unable to republish until reactivated by an admin.`
                      : `Reactivate "${confirmAction.listing.name}" to UNPUBLISHED status? The provider can review and publish it again if eligible.`
          }
          confirmLabel={
            confirmAction.type === 'disable-user'
              ? 'Confirm Disable'
              : confirmAction.type === 'reactivate-user'
                ? 'Confirm Reactivate'
                : confirmAction.type === 'approve-provider'
                  ? 'Confirm Approve'
                  : confirmAction.type === 'reject-provider'
                    ? 'Confirm Reject'
                    : confirmAction.type === 'deactivate-listing'
                      ? 'Confirm Deactivate'
                      : 'Confirm Reactivate'
          }
          confirmVariant={
            confirmAction.type === 'disable-user' ||
            confirmAction.type === 'reject-provider' ||
            confirmAction.type === 'deactivate-listing'
              ? 'danger'
              : 'primary'
          }
          confirming={confirming}
          onConfirm={() => void executeConfirmedAction()}
          onCancel={() => setConfirmAction(null)}
        />
      )}
    </section>
  )
}
