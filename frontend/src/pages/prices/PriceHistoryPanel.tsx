import { useCallback, useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, type HistoryPoint } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { formatDate, formatNumber, formatRupees } from '../../lib/format'
import { Alert, Button, Card, Select, useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'
import { PriceChart } from './PriceChart'

const DAY_CHOICES = [7, 30, 90]

/** History of one crop in one market: chart + the same numbers as a table. */
export function PriceHistoryPanel({ cropId, marketId, onClose }: { cropId: number; marketId: number; onClose: () => void }) {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const errorMessage = useErrorMessage()
  const [days, setDays] = useState(30)
  const [seriesKey, setSeriesKey] = useState<string | null>(null)

  const load = useCallback((s: AbortSignal) => api.priceHistory(cropId, marketId, days, s), [cropId, marketId, days])
  const { state, retry } = useApi(load)

  // A market can report several varieties (and sources); the chart shows one at a time.
  const groups = useMemo(() => {
    const map = new Map<string, HistoryPoint[]>()
    if (state.kind === 'success') {
      for (const p of state.data.points) {
        const key = `${p.variety} · ${p.demo ? 'DEMO' : p.sourceCode}`
        map.set(key, [...(map.get(key) ?? []), p])
      }
    }
    return [...map.entries()].sort((a, b) => b[1].length - a[1].length)
  }, [state])
  const activeKey = seriesKey && groups.some(([k]) => k === seriesKey) ? seriesKey : groups[0]?.[0] ?? null
  const points = groups.find(([k]) => k === activeKey)?.[1] ?? []

  return (
    <Card>
      <div className="mb-4 flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold">{t('prices.history')}</h2>
          {state.kind === 'success' && (
            <p className="text-stone-600">
              {kn ? state.data.cropNameKn : state.data.cropNameEn} · {kn ? state.data.marketNameKn : state.data.marketNameEn}
            </p>
          )}
        </div>
        <div className="flex flex-wrap gap-2">
          {DAY_CHOICES.map((d) => (
            <Button key={d} variant={d === days ? 'primary' : 'secondary'} className="min-h-9 px-3 py-1 text-sm" onClick={() => setDays(d)}>
              {t('prices.days', { n: d })}
            </Button>
          ))}
          <Button variant="ghost" className="min-h-9 px-3 py-1 text-sm" onClick={onClose}>{t('prices.close')}</Button>
        </div>
      </div>

      {state.kind !== 'success' ? (
        <LoadingOrError kind={state.kind} message={state.kind === 'error' ? errorMessage(state.error) : undefined} onRetry={retry} />
      ) : points.length === 0 ? (
        <Alert kind="info">{t('prices.noHistory')}</Alert>
      ) : (
        <div className="space-y-4">
          {groups.length > 1 && (
            <label className="block max-w-sm space-y-1">
              <span className="text-sm font-semibold">{t('prices.series')}</span>
              <Select value={activeKey ?? ''} onChange={(e) => setSeriesKey(e.target.value)}>
                {groups.map(([k]) => <option key={k} value={k}>{k}</option>)}
              </Select>
            </label>
          )}
          <div>
            <p className="font-semibold">{t('prices.chartTitle', { unit: t('prices.perQuintal') })}</p>
            <p className="text-sm text-stone-600">{t('prices.rangeLegend')}</p>
          </div>
          <PriceChart points={points} />
          <div className="overflow-x-auto">
            <table className="w-full min-w-[480px] text-left text-sm">
              <thead>
                <tr className="border-b border-stone-200 text-stone-600">
                  <th className="py-2 pr-3 font-semibold">{t('prices.date')}</th>
                  <th className="px-3 py-2 text-right font-semibold">{t('prices.min')}</th>
                  <th className="px-3 py-2 text-right font-semibold">{t('prices.modal')}</th>
                  <th className="px-3 py-2 text-right font-semibold">{t('prices.max')}</th>
                  <th className="py-2 pl-3 text-right font-semibold">{t('prices.arrivals')}</th>
                </tr>
              </thead>
              <tbody>
                {[...points].reverse().map((p) => (
                  <tr key={p.priceDate} className="border-b border-stone-100">
                    <td className="py-2 pr-3">{formatDate(p.priceDate, i18n.language)}</td>
                    <td className="px-3 py-2 text-right tabular-nums">{formatRupees(p.minPrice)}</td>
                    <td className="px-3 py-2 text-right font-semibold tabular-nums">{formatRupees(p.modalPrice)}</td>
                    <td className="px-3 py-2 text-right tabular-nums">{formatRupees(p.maxPrice)}</td>
                    <td className="py-2 pl-3 text-right tabular-nums">{p.arrivalQuintal === null ? '–' : formatNumber(p.arrivalQuintal)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </Card>
  )
}
