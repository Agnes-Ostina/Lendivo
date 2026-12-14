import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/useAuth'
import { notificationApi } from '../services/notificationApi'
import { ApiError } from '../types/auth'
import {
  NOTIFICATION_TYPE_LABELS,
  NOTIFICATIONS_UPDATED_EVENT,
  resolveSafeNotificationRoute,
  type NotificationItem,
} from '../types/notification'

interface NotificationBellProps {
  autoFetch?: boolean
}

function formatNotificationTime(iso: string): string {
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return iso
  return date.toLocaleString('en-LK', {
    month: 'short',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  })
}

export function NotificationBell({ autoFetch = false }: NotificationBellProps) {
  const { accessToken, user, logout } = useAuth()
  const navigate = useNavigate()

  const [open, setOpen] = useState(false)
  const [unreadCount, setUnreadCount] = useState(0)
  const [items, setItems] = useState<NotificationItem[]>([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [busyAction, setBusyAction] = useState(false)

  const containerRef = useRef<HTMLDivElement | null>(null)

  const handleError = useCallback(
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

  const refreshUnreadCount = useCallback(async () => {
    if (!accessToken) return
    try {
      const res = await notificationApi.getUnreadCount(accessToken)
      setUnreadCount(res.unreadCount)
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        logout('Your session has expired. Please sign in again.')
        navigate('/login', { replace: true })
      }
    }
  }, [accessToken, logout, navigate])

  const loadDropdownItems = useCallback(async () => {
    if (!accessToken) return
    setLoading(true)
    setError(null)
    try {
      const page = await notificationApi.listMyNotifications(accessToken, { page: 0, size: 6 })
      setItems(page.items)
      setUnreadCount(page.unreadCount)
    } catch (err) {
      handleError(err, 'Unable to load notifications.')
    } finally {
      setLoading(false)
    }
  }, [accessToken, handleError])

  useEffect(() => {
    if (!autoFetch || !accessToken) {
      return
    }
    void refreshUnreadCount()
  }, [autoFetch, accessToken, refreshUnreadCount])

  useEffect(() => {
    const onUpdated = (event: Event) => {
      const custom = event as CustomEvent<{ unreadCount?: number }>
      if (typeof custom.detail?.unreadCount === 'number') {
        setUnreadCount(custom.detail.unreadCount)
      }
    }
    window.addEventListener(NOTIFICATIONS_UPDATED_EVENT, onUpdated)
    return () => window.removeEventListener(NOTIFICATIONS_UPDATED_EVENT, onUpdated)
  }, [])

  useEffect(() => {
    if (!open) return
    const handleOutsideClick = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false)
      }
    }
    document.addEventListener('mousedown', handleOutsideClick)
    return () => document.removeEventListener('mousedown', handleOutsideClick)
  }, [open])

  const handleToggle = () => {
    const nextOpen = !open
    setOpen(nextOpen)
    if (nextOpen) {
      void loadDropdownItems()
    }
  }

  const handleMarkRead = async (item: NotificationItem) => {
    if (!accessToken || item.read) return
    setBusyAction(true)
    try {
      const updated = await notificationApi.markAsRead(accessToken, item.id)
      setItems((prev) => prev.map((n) => (n.id === item.id ? updated : n)))
      setUnreadCount((prev) => Math.max(0, prev - 1))
    } catch (err) {
      handleError(err, 'Failed to mark notification as read.')
    } finally {
      setBusyAction(false)
    }
  }

  const handleMarkAllRead = async () => {
    if (!accessToken) return
    setBusyAction(true)
    try {
      await notificationApi.markAllAsRead(accessToken)
      const nowIso = new Date().toISOString()
      setItems((prev) => prev.map((n) => (n.read ? n : { ...n, read: true, readAt: nowIso })))
      setUnreadCount(0)
    } catch (err) {
      handleError(err, 'Failed to mark all notifications as read.')
    } finally {
      setBusyAction(false)
    }
  }

  const handleOpenItem = async (item: NotificationItem) => {
    if (!item.read) {
      await handleMarkRead(item)
    }
    setOpen(false)
    const target = resolveSafeNotificationRoute(item.actionUrl, user?.roles ?? [])
    if (target) {
      navigate(target)
    } else {
      navigate('/notifications')
    }
  }

  return (
    <div className="notification-bell-wrap" ref={containerRef}>
      <button
        type="button"
        className="notification-bell-btn"
        aria-label={
          unreadCount > 0 ? `Notifications (${unreadCount} unread)` : 'Notifications'
        }
        aria-expanded={open}
        aria-haspopup="dialog"
        onClick={handleToggle}
      >
        <span aria-hidden="true" className="notification-bell-icon">
          &#128276;
        </span>
        <span className="notification-bell-label">Notifications</span>
        {unreadCount > 0 && (
          <span className="notification-badge" data-testid="notification-unread-badge">
            {unreadCount > 99 ? '99+' : unreadCount}
          </span>
        )}
      </button>

      {open && (
        <div
          className="notification-popover"
          role="dialog"
          aria-label="Recent notifications"
        >
          <div className="notification-popover-header">
            <strong>Notifications</strong>
            <div className="action-row">
              {unreadCount > 0 && (
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={busyAction}
                  onClick={() => void handleMarkAllRead()}
                >
                  Mark all read
                </button>
              )}
              <Link
                to="/notifications"
                className="nav-link"
                onClick={() => setOpen(false)}
              >
                View all
              </Link>
            </div>
          </div>

          {loading ? (
            <p className="field-hint">Loading notifications...</p>
          ) : error ? (
            <div className="alert alert-error" role="alert">
              <p>{error}</p>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => void loadDropdownItems()}
              >
                Retry
              </button>
            </div>
          ) : items.length === 0 ? (
            <p className="field-hint">You have no notifications yet.</p>
          ) : (
            <ul className="notification-popover-list">
              {items.map((item) => (
                <li
                  key={item.id}
                  className={`notification-popover-item${item.read ? '' : ' unread'}`}
                >
                  <div className="notification-item-top">
                    <span className="status-pill">
                      {NOTIFICATION_TYPE_LABELS[item.notificationType] ?? item.notificationType}
                    </span>
                    <span className="field-hint">{formatNotificationTime(item.createdAt)}</span>
                  </div>
                  <button
                    type="button"
                    className="notification-link-btn"
                    onClick={() => void handleOpenItem(item)}
                  >
                    <strong>{item.title}</strong>
                    <span>{item.message}</span>
                  </button>
                  {!item.read && (
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      disabled={busyAction}
                      onClick={() => void handleMarkRead(item)}
                    >
                      Mark read
                    </button>
                  )}
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
    </div>
  )
}
