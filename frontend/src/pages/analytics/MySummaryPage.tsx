import { useCallback, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useAuth } from '../../auth/AuthContext'
import { api } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { formatNumber, formatQuantity, formatRupees } from '../../lib/format'
import { useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'
import { CropTable, DailyBars, PeriodButtons, ReportButton, Section, StatTile, TileGrid } from './parts'

/** Farmer or buyer: my deals, compared with the market where prices exist. */
export function MySummaryPage() {
  const { t } = useTranslation()
  const { user } = useAuth()
  const role = user?.role === 'BUYER' ? 'BUYER' : 'FARMER'
  const errorMessage = useErrorMessage()
  const [days, setDays] = useState(90)
  const load = useCallback((s: AbortSignal) => api.myAnalytics(role, days, s), [role, days])
  const { state, retry } = useApi(load)
  const farmer = role === 'FARMER'

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold sm:text-3xl">{t(farmer ? 'analytics.farmerTitle' : 'analytics.buyerTitle')}</h1>
        <p className="mt-1 text-stone-600">{t('analytics.myIntro')}</p>
      </div>
      <PeriodButtons days={days} onChange={setDays} />
      {state.kind !== 'success' ? (
        <LoadingOrError kind={state.kind} message={state.kind === 'error' ? errorMessage(state.error) : undefined} onRetry={retry} />
      ) : (
        <>
          <TileGrid>
            <StatTile label={t(farmer ? 'analytics.sales' : 'analytics.purchases')} value={formatRupees(state.data.orders.value)} hint={t('analytics.notCancelled')} />
            <StatTile label={t('analytics.quantity')} value={`${formatQuantity(state.data.orders.quantity)} q`} />
            <StatTile label={t('analytics.orders')} value={formatNumber(state.data.orders.byStatus.CONFIRMED + state.data.orders.byStatus.DELIVERED)}
              hint={t('analytics.orderSplit', { delivered: state.data.orders.byStatus.DELIVERED, cancelled: state.data.orders.byStatus.CANCELLED })} />
            {farmer ? (
              <StatTile label={t('analytics.onOffer')} value={`${formatQuantity(state.data.quantityOnOffer ?? 0)} q`}
                hint={t('analytics.openListings', { count: state.data.listingsOpen ?? 0 })} />
            ) : (
              <StatTile label={t('analytics.transportSpend')} value={formatRupees(state.data.transportFareTotal ?? 0)} />
            )}
          </TileGrid>
          {state.data.offersWaitingForYou > 0 && (
            <p className="rounded-xl bg-amber-50 px-4 py-3 text-amber-900">{t('analytics.waiting', { count: state.data.offersWaitingForYou })}</p>
          )}
          <Section title={t('analytics.valuePerDay')}>
            <DailyBars points={state.data.daily} metric="value" />
          </Section>
          <Section title={t('analytics.byCrop')}>
            <CropTable rows={state.data.byCrop} priceLabel={t(farmer ? 'analytics.yourAvgPrice' : 'analytics.yourAvgPaid')} />
          </Section>
          <Section title={t('analytics.reports')} note={t('analytics.myReportNote')}>
            <ReportButton path={`/api/${farmer ? 'farmer' : 'buyer'}/reports/orders.csv?days=${days}`} label={t('analytics.reportMyOrders', { count: days })} />
          </Section>
          <p className="text-sm text-stone-500">{t('analytics.disclaimer')}</p>
        </>
      )}
    </div>
  )
}
