import { useEffect, useState } from 'react'
import { NavLink, useLocation } from 'react-router'
import { useTranslation } from 'react-i18next'
import { api } from '../../lib/api'

/** Unread count in the header. Checks every minute while the tab is visible, and on every page change. */
export function NotificationBell() {
  const { t } = useTranslation()
  const location = useLocation()
  const [unread, setUnread] = useState(0)

  useEffect(() => {
    let cancelled = false
    const check = () => {
      if (document.visibilityState !== 'visible') return
      api.unreadCount().then((r) => !cancelled && setUnread(r.unread)).catch(() => {})
    }
    check()
    const timer = window.setInterval(check, 60_000)
    window.addEventListener(NOTIFICATIONS_CHANGED, check)
    return () => {
      cancelled = true
      window.clearInterval(timer)
      window.removeEventListener(NOTIFICATIONS_CHANGED, check)
    }
  }, [location.pathname])

  const label = unread > 0 ? t('notify.bellUnread', { count: unread }) : t('notify.bell')
  return (
    <NavLink
      to="/notifications"
      aria-label={label}
      title={label}
      className={({ isActive }) => `relative rounded-lg px-3 py-2 text-sm font-semibold ${isActive ? 'bg-white/20' : 'hover:bg-white/10'}`}
    >
      <span aria-hidden="true">🔔</span>
      <span className="ml-1">{t('nav.notifications')}</span>
      {unread > 0 && (
        <span className="ml-1.5 inline-flex min-w-5 items-center justify-center rounded-full bg-amber-300 px-1.5 text-xs font-bold text-stone-900">
          {unread > 99 ? '99+' : unread}
        </span>
      )}
    </NavLink>
  )
}

/** Pages fire this after marking notifications read, so the count updates at once. */
export const NOTIFICATIONS_CHANGED = 'smartkrishi:notifications-changed'
