import { Link, NavLink, Outlet, useNavigate } from 'react-router'
import { useTranslation } from 'react-i18next'
import { useAuth } from '../auth/AuthContext'
import { DASHBOARD_PATH } from '../lib/api'
import { LanguageSwitch } from '../components/LanguageSwitch'
import { InstallButton, OfflineBanner } from '../components/OfflineBanner'
import { NotificationBell } from '../pages/alerts/NotificationBell'

/** Header + page content. Used by every page. */
export function AppLayout() {
  const { t } = useTranslation()
  const { user, logout } = useAuth()
  const navigate = useNavigate()

  const linkClass = ({ isActive }: { isActive: boolean }) =>
    `rounded-lg px-3 py-2 text-sm font-semibold ${isActive ? 'bg-white/20' : 'hover:bg-white/10'}`

  return (
    <div className="flex min-h-screen flex-col">
      <header className="bg-green-700 text-white">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-3 px-4 py-3">
          <Link to="/" className="flex items-center gap-3">
            <img src="/favicon.svg" alt="" className="h-9 w-9 rounded-lg ring-2 ring-white/30" />
            <span className="text-lg font-semibold sm:text-xl">{t('app.name')}</span>
          </Link>
          <nav className="flex flex-wrap items-center gap-1 sm:gap-2" aria-label="Main">
            {user ? (
              <>
                <NavLink to={DASHBOARD_PATH[user.role]} end className={linkClass}>{t('nav.dashboard')}</NavLink>
                <NavLink to="/prices" end className={linkClass}>{t('nav.prices')}</NavLink>
                <NavLink to="/prices/map" className={linkClass}>{t('nav.priceMap')}</NavLink>
                <NavLink to="/net-return" className={linkClass}>{t('nav.netReturn')}</NavLink>
                <NavLink to="/weather" className={linkClass}>{t('nav.weather')}</NavLink>
                {user.role === 'FARMER' && <NavLink to="/farmer/listings" className={linkClass}>{t('nav.listings')}</NavLink>}
                {user.role === 'BUYER' && <NavLink to="/buyer/market" className={linkClass}>{t('nav.market')}</NavLink>}
                {(user.role === 'FARMER' || user.role === 'BUYER') && <NavLink to="/orders" className={linkClass}>{t('nav.orders')}</NavLink>}
                {user.role === 'TRANSPORTER' && <NavLink to="/transport/trips" className={linkClass}>{t('nav.trips')}</NavLink>}
                <NavLink to="/assistant" className={linkClass}>{t('nav.assistant')}</NavLink>
                {user.role === 'ADMIN' && <NavLink to="/admin/prices" className={linkClass}>{t('nav.priceData')}</NavLink>}
                {user.role === 'ADMIN' && <NavLink to="/admin/price-checks" className={linkClass}>{t('nav.priceChecks')}</NavLink>}
                {user.role === 'ADMIN' && <NavLink to="/admin/analytics" className={linkClass}>{t('nav.analytics')}</NavLink>}
                {user.role !== 'ADMIN' && <NotificationBell />}
                <span className="hidden px-2 text-sm text-green-100 sm:inline">
                  {user.fullName} · {t(`roles.${user.role}`)}
                </span>
                <button
                  onClick={() => {
                    logout()
                    navigate('/login')
                  }}
                  className="rounded-lg px-3 py-2 text-sm font-semibold hover:bg-white/10"
                >
                  {t('nav.logout')}
                </button>
              </>
            ) : (
              <>
                <NavLink to="/login" className={linkClass}>{t('nav.login')}</NavLink>
                <NavLink to="/register" className={linkClass}>{t('nav.register')}</NavLink>
              </>
            )}
            <InstallButton />
            <LanguageSwitch />
          </nav>
        </div>
      </header>
      <OfflineBanner />
      <main className="mx-auto w-full max-w-6xl flex-1 px-4 py-8">
        <Outlet />
      </main>
      <footer className="border-t border-stone-200 py-4 text-center text-xs text-stone-500">
        {t('app.tagline')}
      </footer>
    </div>
  )
}
