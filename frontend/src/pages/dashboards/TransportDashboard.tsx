import { useCallback } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { useErrorMessage } from '../../components/ui'
import { AccountCard, ComingSoonGrid, DashboardHeader, FeatureLinkCard, LoadingOrError } from './DashboardParts'

export function TransportDashboard() {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const load = useCallback((s: AbortSignal) => api.transportProfile(s), [])
  const { state, retry } = useApi(load)

  if (state.kind !== 'success')
    return <LoadingOrError kind={state.kind} message={state.kind === 'error' ? errorMessage(state.error) : undefined} onRetry={retry} />
  const p = state.data
  return (
    <div className="space-y-6">
      <DashboardHeader user={p.user} />
      <AccountCard user={p.user} rows={[[t('dashboard.drivingLicense'), p.drivingLicenseNumber]]} />
      <ComingSoonGrid>
        <FeatureLinkCard icon="📍" title={t('dashboard.transport.requests')} text={t('dashboard.transport.requestsText')} to="/transport/trips" cta={t('nav.trips')} />
        <FeatureLinkCard icon="🚚" title={t('dashboard.transport.vehicles')} text={t('dashboard.transport.vehiclesText')} to="/transport/trips" cta={t('nav.trips')} />
        <FeatureLinkCard icon="💰" title={t('dashboard.transport.earnings')} text={t('dashboard.transport.earningsText')} to="/transport/earnings" cta={t('dashboard.openSummary')} />
      </ComingSoonGrid>
    </div>
  )
}
