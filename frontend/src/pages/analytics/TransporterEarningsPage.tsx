import { useCallback, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { formatNumber, formatQuantity, formatRupees } from '../../lib/format'
import { useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'
import { PeriodButtons, StatTile, TileGrid } from './parts'

/** Transporter: trips and the fares agreed in the app (payment happens outside the app). */
export function TransporterEarningsPage() {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const [days, setDays] = useState(90)
  const load = useCallback((s: AbortSignal) => api.transporterAnalytics(days, s), [days])
  const { state, retry } = useApi(load)
  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold sm:text-3xl">{t('analytics.transportTitle')}</h1>
        <p className="mt-1 text-stone-600">{t('analytics.transportIntro')}</p>
      </div>
      <PeriodButtons days={days} onChange={setDays} />
      {state.kind !== 'success' ? (
        <LoadingOrError kind={state.kind} message={state.kind === 'error' ? errorMessage(state.error) : undefined} onRetry={retry} />
      ) : (
        <>
          <TileGrid>
            <StatTile label={t('analytics.faresDelivered')} value={formatRupees(state.data.deliveredFareTotal)} hint={t('analytics.faresHint')} />
            <StatTile label={t('analytics.tripsDelivered')} value={formatNumber(state.data.tripsByStatus.DELIVERED)} />
            <StatTile label={t('analytics.distance')} value={`${formatNumber(state.data.deliveredDistanceKm)} km`} />
            <StatTile label={t('analytics.carried')} value={`${formatQuantity(state.data.deliveredQuantity)} q`} />
          </TileGrid>
          <TileGrid>
            <StatTile label={t('analytics.tripsActive')} value={formatNumber(state.data.tripsByStatus.ACCEPTED + state.data.tripsByStatus.PICKED_UP)} />
            <StatTile label={t('analytics.vehicles')} value={formatNumber(state.data.vehicles)} />
            <StatTile label={t('analytics.openTrips')} value={formatNumber(state.data.openTripsNow)} />
          </TileGrid>
          <p className="text-sm text-stone-500">{t('analytics.transportDisclaimer')}</p>
        </>
      )}
    </div>
  )
}
