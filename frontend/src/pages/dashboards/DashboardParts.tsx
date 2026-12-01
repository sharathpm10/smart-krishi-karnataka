import type { ReactNode } from 'react'
import { Link, useLocation } from 'react-router'
import { useTranslation } from 'react-i18next'
import type { User } from '../../lib/api'
import { Alert, Card, StatusBadge } from '../../components/ui'

/** Pieces shared by the Farmer, Buyer and Transport dashboards. */

export function DashboardHeader({ user }: { user: User }) {
  const { t } = useTranslation()
  const location = useLocation()
  const justRegistered = (location.state as { justRegistered?: boolean } | null)?.justRegistered
  return (
    <div className="space-y-4">
      {justRegistered && <Alert kind="success">{t('register.success')}</Alert>}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <p className="text-sm font-semibold uppercase tracking-wide text-green-700">{t(`roles.${user.role}`)}</p>
          <h1 className="text-2xl font-semibold sm:text-3xl">{t('dashboard.welcome', { name: user.fullName })}</h1>
        </div>
        <StatusBadge status={user.status} />
      </div>
      {user.status === 'PENDING_VERIFICATION' && (
        <Alert kind="warning">
          <p className="font-semibold">{t('dashboard.pendingTitle')}</p>
          <p>{t('dashboard.pendingText')}</p>
        </Alert>
      )}
    </div>
  )
}

export function AccountCard({ user, rows }: { user: User; rows: [string, string | null | undefined][] }) {
  const { t, i18n } = useTranslation()
  const district = i18n.language === 'kn' ? user.districtNameKn : user.districtNameEn
  const all: [string, string | null | undefined][] = [
    [t('dashboard.accountStatus'), t(`status.${user.status}`)],
    [t('dashboard.district'), district],
    ...rows,
    [t('dashboard.memberSince'), new Date(user.createdAt).toLocaleDateString(i18n.language === 'kn' ? 'kn-IN' : 'en-IN')],
  ]
  return (
    <Card>
      <h2 className="mb-3 text-lg font-semibold">{t('dashboard.yourAccount')}</h2>
      <dl className="grid gap-x-6 gap-y-3 sm:grid-cols-2">
        {all.map(([label, value]) => (
          <div key={label}>
            <dt className="text-sm text-stone-500">{label}</dt>
            <dd className="font-semibold">{value || <span className="font-normal text-stone-400">{t('dashboard.notProvided')}</span>}</dd>
          </div>
        ))}
      </dl>
    </Card>
  )
}

/** A feature that already works: the whole card is a link. */
export function FeatureLinkCard({ icon, title, text, to, cta }: { icon: string; title: string; text: string; to: string; cta?: string }) {
  const { t } = useTranslation()
  return (
    <Link to={to} className="flex gap-4 rounded-2xl border border-green-200 bg-green-50 p-5 transition hover:border-green-400 focus:outline-none focus-visible:ring-4 focus-visible:ring-green-200">
      <span className="text-3xl" aria-hidden>{icon}</span>
      <div>
        <p className="font-semibold">{title}</p>
        <p className="mt-1 text-sm text-stone-600">{text}</p>
        <p className="mt-2 inline-block rounded-full bg-green-700 px-3 py-0.5 text-xs font-semibold text-white">
          {t('dashboard.availableNow')} → {cta ?? t('dashboard.openPrices')}
        </p>
      </div>
    </Link>
  )
}

/** Honest placeholder for features that are planned but not built yet. */
export function ComingSoonCard({ icon, title, text, phase }: { icon: string; title: string; text: string; phase: number }) {
  const { t } = useTranslation()
  return (
    <div className="flex gap-4 rounded-2xl border border-dashed border-stone-300 bg-white p-5">
      <span className="text-3xl" aria-hidden>{icon}</span>
      <div>
        <p className="font-semibold">{title}</p>
        <p className="mt-1 text-sm text-stone-600">{text}</p>
        <p className="mt-2 inline-block rounded-full bg-stone-100 px-3 py-0.5 text-xs font-semibold text-stone-600">
          {t('common.comingSoon', { phase: t('common.phase', { n: phase }) })}
        </p>
      </div>
    </div>
  )
}

export function ComingSoonGrid({ children }: { children: ReactNode }) {
  const { t } = useTranslation()
  return (
    <section>
      <h2 className="mb-3 text-lg font-semibold">{t('dashboard.whatsNext')}</h2>
      <div className="grid gap-4 sm:grid-cols-2">{children}</div>
    </section>
  )
}

export function LoadingOrError({ kind, message, onRetry }: { kind: 'loading' | 'error'; message?: string; onRetry?: () => void }) {
  const { t } = useTranslation()
  if (kind === 'loading') return <p className="py-10 text-center text-stone-500">{t('common.loading')}</p>
  return (
    <Alert kind="error">
      <p>{message}</p>
      {onRetry && <button onClick={onRetry} className="mt-2 font-semibold underline">{t('common.retry')}</button>}
    </Alert>
  )
}
