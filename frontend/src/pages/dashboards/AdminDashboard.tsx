import { useCallback, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, type Role, type User, type UserStatus } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { Alert, Button, Card, StatusBadge, useErrorMessage } from '../../components/ui'
import { FeatureLinkCard, LoadingOrError } from './DashboardParts'

const ROLE_ORDER: Role[] = ['FARMER', 'BUYER', 'TRANSPORTER', 'ADMIN']

export function AdminDashboard() {
  const { t, i18n } = useTranslation()
  const errorMessage = useErrorMessage()
  const [filter, setFilter] = useState<UserStatus | undefined>('PENDING_VERIFICATION')
  const [message, setMessage] = useState<{ kind: 'success' | 'error'; text: string } | null>(null)
  const [busyId, setBusyId] = useState<number | null>(null)

  const loadSummary = useCallback((s: AbortSignal) => api.adminSummary(s), [])
  const summary = useApi(loadSummary)
  const loadUsers = useCallback((s: AbortSignal) => api.adminUsers(filter, s), [filter])
  const users = useApi(loadUsers)
  const loadAudit = useCallback((s: AbortSignal) => api.adminAuditLogs(s), [])
  const audit = useApi(loadAudit)

  const locale = i18n.language === 'kn' ? 'kn-IN' : 'en-IN'

  async function changeStatus(u: User, status: UserStatus) {
    const note = status === 'ACTIVE' ? undefined : window.prompt(t('dashboard.admin.notePrompt')) ?? undefined
    setBusyId(u.id)
    setMessage(null)
    try {
      await api.adminSetStatus(u.id, status, note)
      setMessage({ kind: 'success', text: t('dashboard.admin.updated') })
      users.retry()
      summary.retry()
      audit.retry()
    } catch (e) {
      setMessage({ kind: 'error', text: errorMessage(e) })
    } finally {
      setBusyId(null)
    }
  }

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-semibold sm:text-3xl">{t('dashboard.admin.title')}</h1>

      <FeatureLinkCard icon="📤" title={t('dashboard.admin.priceData')} text={t('dashboard.admin.priceDataText')} to="/admin/prices" cta={t('nav.priceData')} />
      <FeatureLinkCard icon="🔎" title={t('dashboard.admin.priceChecks')} text={t('dashboard.admin.priceChecksText')} to="/admin/price-checks" cta={t('nav.priceChecks')} />
      <FeatureLinkCard icon="📈" title={t('dashboard.admin.analytics')} text={t('dashboard.admin.analyticsText')} to="/admin/analytics" cta={t('nav.analytics')} />

      {summary.state.kind === 'success' ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <Card>
            <p className="text-sm text-stone-500">{t('dashboard.admin.totalUsers')}</p>
            <ul className="mt-2 space-y-1">
              {ROLE_ORDER.map((r) => (
                <li key={r} className="flex justify-between">
                  <span>{t(`roles.${r}`)}</span>
                  <span className="font-semibold tabular-nums">{summary.state.kind === 'success' ? summary.state.data.usersByRole[r] ?? 0 : 0}</span>
                </li>
              ))}
            </ul>
          </Card>
          <Stat label={t('dashboard.admin.pending')} value={summary.state.data.pendingVerification} highlight />
          <Stat label={t('dashboard.admin.suspended')} value={summary.state.data.suspended} />
          <Stat label={t('dashboard.admin.failedLogins')} value={summary.state.data.failedLoginsTotal} />
        </div>
      ) : (
        <LoadingOrError kind={summary.state.kind} message={summary.state.kind === 'error' ? errorMessage(summary.state.error) : undefined} />
      )}

      <Card>
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
          <h2 className="text-lg font-semibold">{t('dashboard.admin.users')}</h2>
          <div className="flex gap-2" role="group">
            <Button variant={filter === 'PENDING_VERIFICATION' ? 'primary' : 'secondary'} onClick={() => setFilter('PENDING_VERIFICATION')}>
              {t('dashboard.admin.filterPending')}
            </Button>
            <Button variant={filter === undefined ? 'primary' : 'secondary'} onClick={() => setFilter(undefined)}>
              {t('dashboard.admin.filterAll')}
            </Button>
          </div>
        </div>
        {message && <div className="mb-4"><Alert kind={message.kind}>{message.text}</Alert></div>}

        {users.state.kind !== 'success' ? (
          <LoadingOrError kind={users.state.kind} message={users.state.kind === 'error' ? errorMessage(users.state.error) : undefined} onRetry={users.retry} />
        ) : users.state.data.length === 0 ? (
          <p className="py-6 text-center text-stone-500">{t('dashboard.admin.noUsers')}</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[720px] text-left">
              <thead className="border-b border-stone-200 text-sm text-stone-500">
                <tr>
                  <th className="py-2 pr-3">{t('dashboard.admin.name')}</th>
                  <th className="py-2 pr-3">{t('dashboard.admin.phone')}</th>
                  <th className="py-2 pr-3">{t('dashboard.admin.role')}</th>
                  <th className="py-2 pr-3">{t('dashboard.district')}</th>
                  <th className="py-2 pr-3">{t('dashboard.admin.status')}</th>
                  <th className="py-2 pr-3">{t('dashboard.admin.registered')}</th>
                  <th className="py-2">{t('dashboard.admin.actions')}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-stone-100">
                {users.state.data.map((u) => (
                  <tr key={u.id} className="align-top">
                    <td className="py-3 pr-3 font-semibold">{u.fullName}</td>
                    <td className="py-3 pr-3 tabular-nums">{u.phone}</td>
                    <td className="py-3 pr-3">{t(`roles.${u.role}`)}</td>
                    <td className="py-3 pr-3">{(i18n.language === 'kn' ? u.districtNameKn : u.districtNameEn) ?? '—'}</td>
                    <td className="py-3 pr-3"><StatusBadge status={u.status} /></td>
                    <td className="py-3 pr-3 text-sm">{new Date(u.createdAt).toLocaleDateString(locale)}</td>
                    <td className="py-3">
                      {u.role !== 'ADMIN' && (
                        <div className="flex flex-wrap gap-2">
                          {u.status === 'PENDING_VERIFICATION' && (
                            <>
                              <Button className="min-h-9 px-3 py-1 text-sm" disabled={busyId === u.id} onClick={() => changeStatus(u, 'ACTIVE')}>
                                {t('dashboard.admin.verify')}
                              </Button>
                              <Button variant="secondary" className="min-h-9 px-3 py-1 text-sm" disabled={busyId === u.id} onClick={() => changeStatus(u, 'REJECTED')}>
                                {t('dashboard.admin.reject')}
                              </Button>
                            </>
                          )}
                          {u.status === 'ACTIVE' && (
                            <Button variant="danger" className="min-h-9 px-3 py-1 text-sm" disabled={busyId === u.id} onClick={() => changeStatus(u, 'SUSPENDED')}>
                              {t('dashboard.admin.suspend')}
                            </Button>
                          )}
                          {(u.status === 'SUSPENDED' || u.status === 'REJECTED') && (
                            <Button variant="secondary" className="min-h-9 px-3 py-1 text-sm" disabled={busyId === u.id} onClick={() => changeStatus(u, 'ACTIVE')}>
                              {t('dashboard.admin.reactivate')}
                            </Button>
                          )}
                        </div>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>

      <Card>
        <h2 className="mb-3 text-lg font-semibold">{t('dashboard.admin.auditTitle')}</h2>
        {audit.state.kind !== 'success' ? (
          <LoadingOrError kind={audit.state.kind} message={audit.state.kind === 'error' ? errorMessage(audit.state.error) : undefined} />
        ) : (
          <div className="max-h-80 overflow-auto">
            <table className="w-full min-w-[600px] text-left text-sm">
              <thead className="sticky top-0 border-b border-stone-200 bg-white text-stone-500">
                <tr>
                  <th className="py-2 pr-3">{t('dashboard.admin.auditTime')}</th>
                  <th className="py-2 pr-3">{t('dashboard.admin.auditAction')}</th>
                  <th className="py-2 pr-3">{t('dashboard.admin.auditUser')}</th>
                  <th className="py-2">{t('dashboard.admin.auditDetails')}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-stone-100">
                {audit.state.data.map((a) => (
                  <tr key={a.id}>
                    <td className="py-2 pr-3 whitespace-nowrap">{new Date(a.createdAt).toLocaleString(locale)}</td>
                    <td className="py-2 pr-3 font-mono text-xs">{a.action}</td>
                    <td className="py-2 pr-3">{a.userId ?? '—'}</td>
                    <td className="py-2">{a.details ?? ''}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>
    </div>
  )
}

function Stat({ label, value, highlight }: { label: string; value: number; highlight?: boolean }) {
  return (
    <Card className={highlight && value > 0 ? 'border-amber-300 bg-amber-50' : ''}>
      <p className="text-sm text-stone-500">{label}</p>
      <p className="mt-2 text-3xl font-semibold tabular-nums">{value}</p>
    </Card>
  )
}
