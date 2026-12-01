import { useCallback } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { useErrorMessage } from '../../components/ui'
import { AccountCard, ComingSoonCard, ComingSoonGrid, DashboardHeader, FeatureLinkCard, LoadingOrError } from './DashboardParts'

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
        <ComingSoonCard icon="📝" title={t('dashboard.buyer.requirements')} text={t('dashboard.buyer.requirementsText')} phase={5} />
        <ComingSoonCard icon="🔍" title={t('dashboard.buyer.listings')} text={t('dashboard.buyer.listingsText')} phase={5} />
        <ComingSoonCard icon="🤝" title={t('dashboard.buyer.offers')} text={t('dashboard.buyer.offersText')} phase={5} />
      </ComingSoonGrid>
    </div>
  )
}
