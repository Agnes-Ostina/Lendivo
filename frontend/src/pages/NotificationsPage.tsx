import { useCallback, useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../context/useAuth'
import { notificationApi } from '../services/notificationApi'
import { ApiError } from '../types/auth'
import {
  NOTIFICATION_TYPE_LABELS,
  NOTIFICATIONS_UPDATED_EVENT,
  resolveSafeNotificationRoute,
  type NotificationItem,
  type NotificationPageResponse,
} from '../types/notification'

function formatFullTimestamp(iso: string): string {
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

function broadcastUnreadCount(unreadCount: number) {
  window.dispatchEvent(
    new CustomEvent(NOTIFICATIONS_UPDATED_EVENT, { detail: { unreadCount } }),
  )
}

export function NotificationsPage() {
  const { accessToken, user, logout } = useAuth()
  const navigate = useNavigate()

  const [unreadOnly, setUnreadOnly] = useState(false)
  const [page, setPage] = useState(0)
  const [data, setData] = useState<NotificationPageResponse | null>(null)
  const [loading, setLoading] = useState(true)
  const [busyId, setBusyId] = useState<string | null>(null)
  const [markingAll, setMarkingAll] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [feedback, setFeedback] = useState<string | null>(null)

  const handleApiError = useCallback(
    (err: unknown, fallback: string) => {
      if (err instanceof ApiError) {
        if (err.status === 401) {
          logout('Your session has expired. Please sign in again.')
          navigate('/login', { replace: true })
          return
        }
        setError(err.message)
        return
      }
      setError(fallback)
    },
    [logout, navigate],
  )

  const loadNotifications = useCallback(async () => {
    if (!accessToken) return
    setLoading(true)
    setError(null)
    try {
      const response = await notificationApi.listMyNotifications(accessToken, {
        unreadOnly,
        page,
        size: 15,
      })
      setData(response)
    } catch (err) {
      handleApiError(err, 'Failed to load notifications.')
    } finally {
      setLoading(false)
    }
  }, [accessToken, unreadOnly, page, handleApiError])

  useEffect(() => {
    void loadNotifications()
  }, [loadNotifications])

  useEffect(() => {
    if (data) {
      broadcastUnreadCount(data.unreadCount)
    }
  }, [data])

  const handleMarkAsRead = async (item: NotificationItem) => {
    if (!accessToken || item.read) return
    setBusyId(item.id)
    setError(null)
    setFeedback(null)
    try {
      const updated = await notificationApi.markAsRead(accessToken, item.id)
      setData((prev) => {
        if (!prev) return prev
        const nextUnread = Math.max(0, prev.unreadCount - 1)
        const nextItems = unreadOnly
          ? prev.items.filter((n) => n.id !== item.id)
          : prev.items.map((n) => (n.id === item.id ? updated : n))
        return {
          ...prev,
          items: nextItems,
          unreadCount: nextUnread,
        }
      })
    } catch (err) {
      handleApiError(err, 'Unable to mark notification as read.')
    } finally {
      setBusyId(null)
    }
  }

  const handleMarkAllRead = async () => {
    if (!accessToken) return
    setMarkingAll(true)
    setError(null)
    setFeedback(null)
    try {
      const res = await notificationApi.markAllAsRead(accessToken)
      broadcastUnreadCount(res.unreadCount)
      setFeedback(
        res.updatedCount > 0
          ? `Marked ${res.updatedCount} notification${res.updatedCount === 1 ? '' : 's'} as read.`
          : 'All notifications are already marked as read.',
      )
      await loadNotifications()
    } catch (err) {
      handleApiError(err, 'Unable to mark all notifications as read.')
    } finally {
      setMarkingAll(false)
    }
  }

  const handleNavigateToWorkflow = async (item: NotificationItem) => {
    if (!item.read) {
      await handleMarkAsRead(item)
    }
    const target = resolveSafeNotificationRoute(item.actionUrl, user?.roles ?? [])
    if (target) {
      navigate(target)
    }
  }

  const unreadCount = data?.unreadCount ?? 0

  return (
    <section className="dashboard-card notifications-page" aria-labelledby="notifications-heading">
      <div className="dashboard-header">
        <div>
          <p className="eyebrow">Activity & Alerts</p>
          <h1 id="notifications-heading">Notifications</h1>
          <p className="subtitle">
            Stay updated on reservations, verified payments, inspections, settlements, provider
            reviews, and relocation decisions.
          </p>
        </div>
        <div className="action-row">
          <span className="status-pill" data-testid="notifications-page-unread-summary">
            {unreadCount} unread
          </span>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            disabled={markingAll || unreadCount === 0}
            onClick={() => void handleMarkAllRead()}
          >
            {markingAll ? 'Marking...' : 'Mark all as read'}
          </button>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            disabled={loading}
            onClick={() => void loadNotifications()}
          >
            Refresh
          </button>
        </div>
      </div>

      <div className="action-row" role="group" aria-label="Notification filter">
        <button
          type="button"
          className={`btn btn-sm ${!unreadOnly ? 'btn-primary' : 'btn-secondary'}`}
          onClick={() => {
            setUnreadOnly(false)
            setPage(0)
          }}
        >
          All notifications
        </button>
        <button
          type="button"
          className={`btn btn-sm ${unreadOnly ? 'btn-primary' : 'btn-secondary'}`}
          onClick={() => {
            setUnreadOnly(true)
            setPage(0)
          }}
        >
          Unread only
        </button>
      </div>

      {feedback && (
        <div className="alert alert-success" role="status">
          {feedback}
        </div>
      )}

      {error && (
        <div className="alert alert-error" role="alert">
          <p>{error}</p>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => void loadNotifications()}
          >
            Retry
          </button>
        </div>
      )}

      {loading && !data ? (
        <p className="loading-state" role="status">
          Loading your notifications...
        </p>
      ) : !data || data.items.length === 0 ? (
        <div className="empty-state">
          <h2>{unreadOnly ? 'No unread notifications' : 'No notifications yet'}</h2>
          <p className="field-hint">
            {unreadOnly
              ? 'You are all caught up. Switch to "All notifications" to review past alerts.'
              : 'Important reservation, payment, inspection, and relocation alerts will appear here.'}
          </p>
        </div>
      ) : (
        <>
          <ul className="notifications-list">
            {data.items.map((item) => {
              const safeRoute = resolveSafeNotificationRoute(item.actionUrl, user?.roles ?? [])
              return (
                <li
                  key={item.id}
                  className={`notification-card${item.read ? ' read' : ' unread'}`}
                  data-read={item.read ? 'true' : 'false'}
                >
                  <div className="notification-card-header">
                    <div className="action-row">
                      <span className="status-pill">
                        {NOTIFICATION_TYPE_LABELS[item.notificationType] ?? item.notificationType}
                      </span>
                      <span
                        className={`status-pill ${item.read ? '' : 'status-pill-pending'}`}
                      >
                        {item.read ? 'Read' : 'Unread'}
                      </span>
                    </div>
                    <span className="field-hint">{formatFullTimestamp(item.createdAt)}</span>
                  </div>

                  <h2 className="notification-card-title">{item.title}</h2>
                  <p className="notification-card-message">{item.message}</p>

                  <div className="action-row">
                    {safeRoute && (
                      <button
                        type="button"
                        className="btn btn-primary btn-sm"
                        onClick={() => void handleNavigateToWorkflow(item)}
                      >
                        Open related page
                      </button>
                    )}
                    {!item.read && (
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        disabled={busyId === item.id}
                        onClick={() => void handleMarkAsRead(item)}
                      >
                        {busyId === item.id ? 'Updating...' : 'Mark as read'}
                      </button>
                    )}
                  </div>
                </li>
              )
            })}
          </ul>

          <div className="admin-pagination">
            <span className="field-hint">
              Page {data.totalPages === 0 ? 0 : data.page + 1} of {data.totalPages} (
              {data.totalElements} total)
            </span>
            <div className="action-row">
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                disabled={!data.hasPrevious}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
              >
                Previous
              </button>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                disabled={!data.hasNext}
                onClick={() => setPage((p) => p + 1)}
              >
                Next
              </button>
            </div>
          </div>
        </>
      )}
    </section>
  )
}
