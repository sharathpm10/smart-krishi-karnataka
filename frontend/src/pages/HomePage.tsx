import { Link, Navigate } from 'react-router'
import { useTranslation } from 'react-i18next'
import { useAuth } from '../auth/AuthContext'
import { DASHBOARD_PATH } from '../lib/api'
import { StatusCard } from '../components/StatusCard'
import { Alert, Card } from '../components/ui'

export function HomePage() {
  const { t } = useTranslation()
  const { user } = useAuth()
  if (user) return <Navigate to={DASHBOARD_PATH[user.role]} replace />

  return (
    <div className="space-y-8">
      <section className="rounded-3xl bg-gradient-to-br from-green-700 to-green-900 px-6 py-10 text-white sm:px-10">
        <h1 className="max-w-2xl text-3xl font-semibold leading-tight sm:text-4xl">{t('home.heroTitle')}</h1>
        <p className="mt-4 max-w-2xl text-lg text-green-50">{t('home.heroText')}</p>
        <div className="mt-6 flex flex-wrap gap-3">
          <Link to="/register" className="rounded-xl bg-white px-6 py-3 font-semibold text-green-800 hover:bg-green-50">
            {t('home.getStarted')}
          </Link>
          <Link to="/login" className="rounded-xl border border-white/60 px-6 py-3 font-semibold hover:bg-white/10">
            {t('home.haveAccount')}
          </Link>
        </div>
      </section>

      <Alert kind="warning">{t('home.starterNote')}</Alert>

      <Card>
        <h2 className="mb-4 text-lg font-semibold">{t('home.howItWorks')}</h2>
        <ol className="grid gap-3 sm:grid-cols-3">
          {(['step1', 'step2', 'step3'] as const).map((s, i) => (
            <li key={s} className="flex gap-3 rounded-xl bg-stone-50 p-4">
              <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-green-700 font-semibold text-white">{i + 1}</span>
              <span>{t(`home.${s}`)}</span>
            </li>
          ))}
        </ol>
      </Card>

      <StatusCard />
    </div>
  )
}
