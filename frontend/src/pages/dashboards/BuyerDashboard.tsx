import { useCallback } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { useErrorMessage } from '../../components/ui'
import { AccountCard, ComingSoonGrid, DashboardHeader, FeatureLinkCard, LoadingOrError } from './DashboardParts'

export function BuyerDashboard() {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const load = useCallback((s: AbortSignal) => api.buyerProfile(s), [])
  const { state, retry } = useApi(load)

  if (state.kind !== 'success')
    return <LoadingOrError kind={state.kind} message={state.kind === 'error' ? errorMessage(state.error) : undefined} onRetry={retry} />
  const p = state.data
  return (
    <div className="space-y-6">
      <DashboardHeader user={p.user} />
      <AccountCard
        user={p.user}
        rows={[
          [t('dashboard.business'), p.businessName],
          [t('dashboard.gst'), p.gstNumber],
          [t('dashboard.apmcLicense'), p.apmcLicenseNumber],
        ]}
      />
      <ComingSoonGrid>
        <FeatureLinkCard icon="📊" title={t('dashboard.farmer.prices')} text={t('dashboard.farmer.pricesText')} to="/prices" />
        <FeatureLinkCard icon="🔍" title={t('dashboard.buyer.listings')} text={t('dashboard.buyer.listingsText')} to="/buyer/market" cta={t('nav.market')} />
        <FeatureLinkCard icon="📦" title={t('dashboard.orders')} text={t('dashboard.ordersText')} to="/orders" cta={t('nav.orders')} />
        <FeatureLinkCard icon="🎯" title={t('dashboard.buyer.matching')} text={t('dashboard.buyer.matchingText')} to="/buyer/market" cta={t('nav.market')} />
        <FeatureLinkCard icon="💬" title={t('dashboard.assistant')} text={t('dashboard.assistantText')} to="/assistant" cta={t('nav.assistant')} />
        <FeatureLinkCard icon="🔔" title={t('dashboard.farmer.alerts')} text={t('dashboard.farmer.alertsText')} to="/alerts" cta={t('alerts.manage')} />
        <FeatureLinkCard icon="📈" title={t('dashboard.summary')} text={t('dashboard.summaryTextBuyer')} to="/summary" cta={t('dashboard.openSummary')} />
      </ComingSoonGrid>
    </div>
  )
}
