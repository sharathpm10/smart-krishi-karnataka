import { useCallback, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { formatDate, formatNumber, formatRupees } from '../../lib/format'
import { useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'
import { CropTable, DailyBars, PeriodButtons, ReportButton, Section, StatTile, TileGrid } from './parts'

/** Admin: how the platform is being used, from its own records, plus CSV reports. */
export function AdminAnalyticsPage() {
  const { t, i18n } = useTranslation()
  const errorMessage = useErrorMessage()
  const [days, setDays] = useState(30)
  const load = useCallback((s: AbortSignal) => api.adminAnalytics(days, s), [days])
  const { state, retry } = useApi(load)

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold sm:text-3xl">{t('analytics.adminTitle')}</h1>
        <p className="mt-1 text-stone-600">{t('analytics.adminIntro')}</p>
      </div>
      <PeriodButtons days={days} onChange={setDays} />
      {state.kind !== 'success' ? (
        <LoadingOrError kind={state.kind} message={state.kind === 'error' ? errorMessage(state.error) : undefined} onRetry={retry} />
      ) : (
        (() => {
          const d = state.data
          const roles = d.users.byRole
          return (
            <>
              <TileGrid>
                <StatTile label={t('analytics.dealValue')} value={formatRupees(d.orders.value)} hint={t('analytics.notCancelled')} />
                <StatTile label={t('analytics.orders')} value={formatNumber(d.orders.byStatus.CONFIRMED + d.orders.byStatus.DELIVERED)}
                  hint={t('analytics.orderSplit', { delivered: d.orders.byStatus.DELIVERED, cancelled: d.orders.byStatus.CANCELLED })} />
                <StatTile label={t('analytics.acceptRate')} value={d.trade.acceptRatePercent === null ? '–' : `${d.trade.acceptRatePercent}%`}
                  hint={t('analytics.acceptRateHint', { accepted: d.trade.offersAccepted, decided: d.trade.offersDecided })} />
                <StatTile label={t('analytics.stepsToDeal')} value={d.trade.avgStepsToDeal ?? '–'} hint={t('analytics.stepsHint')} />
              </TileGrid>

              <Section title={t('analytics.ordersPerDay')}>
                <DailyBars points={d.daily} metric="orders" />
              </Section>

              <Section title={t('analytics.byCrop')}>
                <CropTable rows={d.byCrop} priceLabel={t('analytics.avgDealPrice')} />
              </Section>

              <div className="grid gap-6 lg:grid-cols-2">
                <Section title={t('analytics.users')}>
                  <dl className="grid grid-cols-2 gap-y-2 text-sm">
                    {(['FARMER', 'BUYER', 'TRANSPORTER', 'ADMIN'] as const).map((r) => (
                      <div key={r} className="contents"><dt className="text-stone-600">{t(`roles.${r}`)}</dt><dd className="text-right font-semibold tabular-nums">{roles[r] ?? 0}</dd></div>
                    ))}
                    <dt className="text-stone-600">{t('analytics.pending')}</dt><dd className="text-right font-semibold tabular-nums">{d.users.pending}</dd>
                    <dt className="text-stone-600">{t('analytics.suspended')}</dt><dd className="text-right font-semibold tabular-nums">{d.users.suspended}</dd>
                    <dt className="text-stone-600">{t('analytics.newUsers')}</dt><dd className="text-right font-semibold tabular-nums">{d.users.newInPeriod}</dd>
                  </dl>
                </Section>
                <Section title={t('analytics.marketplace')}>
                  <dl className="grid grid-cols-2 gap-y-2 text-sm">
                    <dt className="text-stone-600">{t('analytics.listingsOpen')}</dt><dd className="text-right font-semibold tabular-nums">{d.trade.listingsOpen}</dd>
                    <dt className="text-stone-600">{t('analytics.listingsNew')}</dt><dd className="text-right font-semibold tabular-nums">{d.trade.listingsInPeriod}</dd>
                    <dt className="text-stone-600">{t('analytics.offersNew')}</dt><dd className="text-right font-semibold tabular-nums">{d.trade.offersInPeriod}</dd>
                    <dt className="text-stone-600">{t('analytics.quantityTraded')}</dt><dd className="text-right font-semibold tabular-nums">{formatNumber(d.orders.quantity)} q</dd>
                    <dt className="text-stone-600">{t('analytics.tripsDelivered')}</dt><dd className="text-right font-semibold tabular-nums">{d.transport.byStatus.DELIVERED ?? 0}</dd>
                    <dt className="text-stone-600">{t('analytics.fareTotal')}</dt><dd className="text-right font-semibold tabular-nums">{formatRupees(d.transport.fareTotal)}</dd>
                  </dl>
                </Section>
                <Section title={t('analytics.priceData')}>
                  <dl className="grid grid-cols-2 gap-y-2 text-sm">
                    <dt className="text-stone-600">{t('analytics.realRows')}</dt><dd className="text-right font-semibold tabular-nums">{formatNumber(d.prices.realRows)}</dd>
                    <dt className="text-stone-600">{t('analytics.demoRows')}</dt><dd className="text-right font-semibold tabular-nums">{formatNumber(d.prices.demoRows)}</dd>
                    <dt className="text-stone-600">{t('analytics.marketsReporting')}</dt><dd className="text-right font-semibold tabular-nums">{d.prices.marketsReporting}</dd>
                    <dt className="text-stone-600">{t('analytics.uploads')}</dt><dd className="text-right font-semibold tabular-nums">{d.prices.uploadsInPeriod}</dd>
                    <dt className="text-stone-600">{t('analytics.latestReal')}</dt>
                    <dd className="text-right font-semibold">{d.prices.latestRealDate ? formatDate(d.prices.latestRealDate, i18n.language) : t('analytics.noneYet')}</dd>
                  </dl>
                </Section>
                <Section title={t('analytics.reports')} note={t('analytics.reportsNote')}>
                  <div className="flex flex-col gap-3">
                    <ReportButton path={`/api/admin/reports/orders.csv?days=${days}`} label={t('analytics.reportOrders', { count: days })} />
                    <ReportButton path={`/api/admin/reports/prices.csv?days=${days}`} label={t('analytics.reportPrices', { count: days })} />
                    <ReportButton path="/api/admin/reports/users.csv" label={t('analytics.reportUsers')} />
                  </div>
                </Section>
              </div>
            </>
          )
        })()
      )}
    </div>
  )
}
