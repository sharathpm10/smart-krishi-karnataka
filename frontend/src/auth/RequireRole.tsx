import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router'
import { useTranslation } from 'react-i18next'
import { useAuth } from './AuthContext'
import { DASHBOARD_PATH, type Role } from '../lib/api'

/**
 * Route guard: shows the page only to logged-in users with the right role.
 * Without a role, any logged-in user may see the page (e.g. market prices).
 * This is for user experience only; the REAL protection is on the backend,
 * which checks the token and role on every request.
 */
export function RequireRole({ role, roles, children }: { role?: Role; roles?: Role[]; children: ReactNode }) {
  const { user, initializing } = useAuth()
  const location = useLocation()
  const { t } = useTranslation()

  if (initializing) return <p className="p-8 text-center text-stone-500">{t('common.loading')}</p>
  if (!user) return <Navigate to="/login" replace state={{ from: location.pathname }} />
  if ((role && user.role !== role) || (roles && !roles.includes(user.role))) return <Navigate to={DASHBOARD_PATH[user.role]} replace />
  return <>{children}</>
}
