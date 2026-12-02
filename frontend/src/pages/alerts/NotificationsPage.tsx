import { useCallback, useState } from 'react'
import { Link } from 'react-router'
import { useTranslation } from 'react-i18next'
import { useAuth } from '../../auth/AuthContext'
import { api, DASHBOARD_PATH, type AppNotification, type Role } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { formatDateTime, formatQuantity, formatRupees } from '../../lib/format'
import { Alert, Button, useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'
import { DemoBadge } from '../prices/PricesPage'
import { NOTIFICATIONS_CHANGED } from './NotificationBell'

/** Where a notification leads. */
function linkFor(n: AppNotification, role: Role): string {
  if (n.type === 'PRICE_ALERT') return '/prices'
  if (n.type === 'ACCOUNT_ACTIVE') return DASHBOARD_PATH[role]
  if (n.type.startsWith('OFFER_') && n.type !== 'OFFER_ACCEPTED') return role === 'FARMER' ? '/farmer/listings' : '/buyer/market'
  return '/orders'
}

export function NotificationText({ n }: { n: AppNotification }) {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  return (
    <>
      {t(`notify.types.${n.type}`, {
        crop: (kn ? n.cropNameKn : n.cropNameEn) ?? '',
        market: (kn ? n.marketNameKn : n.marketNameEn) ?? '',
        price: n.price === null ? '' : formatRupees(n.price),
        qty: n.quantity === null ? '' : formatQuantity(n.quantity),
        line: n.alertThreshold === null ? '' : formatRupees(n.alertThreshold),
        direction: n.alertDirection === 'BELOW' ? t('alerts.below') : t('alerts.above'),
      })}
    </>
  )
}

/** In-app notifications. Nothing is sent by SMS or e-mail; the page says so. */
export function NotificationsPage() {
  const { t, i18n } = useTranslation()
  const { user } = useAuth()
  const errorMessage = useErrorMessage()
  const load = useCallback((s: AbortSignal) => api.notifications(s), [])
  const { state, retry } = useApi(load)
  const [busy, setBusy] = useState(false)

  const changed = () => {
    window.dispatchEvent(new Event(NOTIFICATIONS_CHANGED))
    retry()
  }

  const readAll = async () => {
    setBusy(true)
    try {
      await api.markAllNotificationsRead()
      changed()
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-2xl font-semibold sm:text-3xl">{t('notify.title')}</h1>
          <p className="mt-1 text-stone-600">{t('notify.intro')}</p>
        </div>
        <div className="flex flex-wrap gap-2">
          {user?.role !== 'ADMIN' && (
            <Link to="/alerts" className="rounded-xl border border-green-700 px-4 py-2 font-semibold text-green-800 hover:bg-green-50">
              🔔 {t('alerts.manage')}
            </Link>
          )}
          {state.kind === 'success' && state.data.unread > 0 && (
            <Button variant="secondary" onClick={readAll} disabled={busy}>{t('notify.markAll')}</Button>
          )}
        </div>
      </div>
      {state.kind !== 'success' ? (
        <LoadingOrError kind={state.kind} message={state.kind === 'error' ? errorMessage(state.error) : undefined} onRetry={retry} />
      ) : state.data.items.length === 0 ? (
        <Alert kind="info">{t('notify.empty')}</Alert>
      ) : (
        <section className="overflow-hidden rounded-2xl border border-stone-200 bg-white shadow-sm">
          <ul className="divide-y divide-stone-100">
            {state.data.items.map((n) => (
              <li key={n.id} className={`flex flex-wrap items-start gap-3 px-5 py-4 ${n.read ? '' : 'bg-green-50'}`}>
                <span className="mt-0.5 text-xl" aria-hidden="true">{ICONS[n.type] ?? '🔔'}</span>
                <div className="min-w-0 flex-1">
                  <p className={n.read ? 'text-stone-700' : 'font-semibold text-stone-900'}>
                    {!n.read && <span className="sr-only">{t('notify.unread')}: </span>}
                    <NotificationText n={n} /> {n.demo && <DemoBadge />}
                  </p>
                  <p className="mt-0.5 text-xs text-stone-500">{formatDateTime(n.createdAt, i18n.language)}</p>
                </div>
                <Link
                  to={user ? linkFor(n, user.role) : '/'}
                  onClick={() => !n.read && api.markNotificationRead(n.id).then(() => window.dispatchEvent(new Event(NOTIFICATIONS_CHANGED))).catch(() => {})}
                  className="rounded-lg px-3 py-1.5 text-sm font-semibold text-green-800 hover:bg-green-100"
                >
                  {t('notify.open')}
                </Link>
              </li>
            ))}
          </ul>
        </section>
      )}
      <p className="text-sm text-stone-500">{t('notify.noSms')}</p>
    </div>
  )
}

const ICONS: Partial<Record<AppNotification['type'], string>> = {
  OFFER_RECEIVED: '🤝', OFFER_COUNTERED: '↩️', OFFER_ACCEPTED: '✅', OFFER_REJECTED: '✖️', OFFER_WITHDRAWN: '↪️',
  ORDER_CANCELLED: '⚠️', ORDER_DELIVERED: '📦', TRANSPORT_ACCEPTED: '🚚', TRANSPORT_PICKED_UP: '🚚', TRANSPORT_DELIVERED: '🏁',
  ACCOUNT_ACTIVE: '🎉', PRICE_ALERT: '📈',
}
