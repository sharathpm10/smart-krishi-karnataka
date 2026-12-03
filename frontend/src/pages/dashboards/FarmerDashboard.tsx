import { useCallback } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { useErrorMessage } from '../../components/ui'
import { DistrictWeatherCard } from '../../components/Weather'
import { AccountCard, ComingSoonGrid, DashboardHeader, FeatureLinkCard, LoadingOrError } from './DashboardParts'

/** Kept deliberately simple: big text, few choices. */
export function FarmerDashboard() {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const load = useCallback((s: AbortSignal) => api.farmerProfile(s), [])
  const { state, retry } = useApi(load)

  if (state.kind !== 'success')
    return <LoadingOrError kind={state.kind} message={state.kind === 'error' ? errorMessage(state.error) : undefined} onRetry={retry} />
  const p = state.data
  return (
    <div className="space-y-6">
      <DashboardHeader user={p.user} />
      <AccountCard user={p.user} rows={[[t('dashboard.village'), p.village], [t('dashboard.taluk'), p.taluk]]} />
      {p.user.districtId !== null && <DistrictWeatherCard districtId={p.user.districtId} />}
      <ComingSoonGrid>
        <FeatureLinkCard icon="📊" title={t('dashboard.farmer.prices')} text={t('dashboard.farmer.pricesText')} to="/prices" />
        <FeatureLinkCard icon="🧮" title={t('dashboard.farmer.compare')} text={t('dashboard.farmer.compareText')} to="/net-return" cta={t('dashboard.openCalculator')} />
        <FeatureLinkCard icon="🌾" title={t('dashboard.farmer.listings')} text={t('dashboard.farmer.listingsText')} to="/farmer/listings" cta={t('nav.listings')} />
        <FeatureLinkCard icon="📦" title={t('dashboard.orders')} text={t('dashboard.ordersText')} to="/orders" cta={t('nav.orders')} />
        <FeatureLinkCard icon="📷" title={t('dashboard.farmer.photo')} text={t('dashboard.farmer.photoText')} to="/photo-check" cta={t('dashboard.openPhoto')} />
        <FeatureLinkCard icon="💬" title={t('dashboard.assistant')} text={t('dashboard.assistantText')} to="/assistant" cta={t('nav.assistant')} />
        <FeatureLinkCard icon="🔔" title={t('dashboard.farmer.alerts')} text={t('dashboard.farmer.alertsText')} to="/alerts" cta={t('alerts.manage')} />
        <FeatureLinkCard icon="📈" title={t('dashboard.summary')} text={t('dashboard.summaryTextFarmer')} to="/summary" cta={t('dashboard.openSummary')} />
      </ComingSoonGrid>
    </div>
  )
}
