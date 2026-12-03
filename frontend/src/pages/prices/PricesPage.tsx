import { useCallback, useEffect, useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, type Crop, type District, type PriceRow } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { formatDate, formatNumber, formatRupees } from '../../lib/format'
import { Alert, Button, Card, Field, Select, useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'
import { PriceHistoryPanel } from './PriceHistoryPanel'
import { ForecastPanel } from '../insights/ForecastPanel'
import { Link } from 'react-router'
import { useAuth } from '../../auth/AuthContext'
import { SpeakButton, pricesSpeech } from '../../components/SpeakButton'

export function DemoBadge() {
  const { t } = useTranslation()
  return <span className="inline-block rounded-md bg-amber-100 px-2 py-0.5 text-xs font-bold tracking-wide text-amber-900">{t('prices.demoBadge')}</span>
}

/** "Today", "Yesterday" or "5 days old" (amber when the price is old). */
function AgeLabel({ row }: { row: PriceRow }) {
  const { t } = useTranslation()
  if (row.daysOld <= 0) return <span className="text-xs text-green-800">{t('prices.today')}</span>
  if (row.daysOld === 1) return <span className="text-xs text-stone-600">{t('prices.yesterday')}</span>
  return (
    <span className={`text-xs ${row.stale ? 'rounded bg-amber-50 px-1.5 font-semibold text-amber-900' : 'text-stone-600'}`}>
      {row.stale && '⚠ '}
      {t('prices.oldBadge', { count: row.daysOld })}
    </span>
  )
}

/** Market price board: choose a crop (and a district), see each market's latest price. */
export function PricesPage() {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const { user } = useAuth()
  const errorMessage = useErrorMessage()

  const loadLists = useCallback(async (s: AbortSignal) => {
    const [crops, districts] = await Promise.all([api.crops(s), api.districts(s)])
    return { crops, districts }
  }, [])
  const lists = useApi(loadLists)

  const [cropId, setCropId] = useState<number | null>(null)
  const [districtId, setDistrictId] = useState<number | undefined>(undefined)
  const [selected, setSelected] = useState<PriceRow | null>(null)

  // Choose a default crop once the list arrives (Tomato if present).
  useEffect(() => {
    if (lists.state.kind === 'success' && cropId === null) {
      const crops = lists.state.data.crops
      setCropId((crops.find((c) => c.code === 'TOMATO') ?? crops[0])?.id ?? null)
    }
  }, [lists.state, cropId])

  const loadPrices = useCallback(
    (s: AbortSignal) => (cropId === null ? new Promise<never>(() => {}) : api.latestPrices(cropId, districtId, s)),
    [cropId, districtId],
  )
  const prices = useApi(loadPrices)

  const sortedCrops = useMemo<Crop[]>(() => {
    if (lists.state.kind !== 'success') return []
    return [...lists.state.data.crops].sort((a, b) => (kn ? a.nameKn.localeCompare(b.nameKn, 'kn') : a.nameEn.localeCompare(b.nameEn)))
  }, [lists.state, kn])

  if (lists.state.kind !== 'success')
    return <LoadingOrError kind={lists.state.kind} message={lists.state.kind === 'error' ? errorMessage(lists.state.error) : undefined} onRetry={lists.retry} />
  const districts: District[] = lists.state.data.districts

  const data = prices.state.kind === 'success' ? prices.state.data : null
  const anyDemo = data?.rows.some((r) => r.demo) ?? false
  const anyStale = data?.rows.some((r) => r.stale) ?? false

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold sm:text-3xl">{t('prices.title')}</h1>
        <p className="mt-1 text-stone-600">{t('prices.intro')}</p>
        <Link to="/prices/map" className="mr-4 mt-2 inline-block font-semibold text-green-800 underline">🗺 {t('priceMap.openFromPrices')}</Link>
        {user && user.role !== 'ADMIN' && (
          <Link to="/alerts" className="mt-2 inline-block font-semibold text-green-800 underline">🔔 {t('alerts.setFromPrices')}</Link>
        )}
      </div>

      <Card>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="crop" label={t('prices.crop')}>
            <Select
              id="crop"
              value={cropId ?? ''}
              onChange={(e) => {
                setCropId(Number(e.target.value))
                setSelected(null)
              }}
            >
              {sortedCrops.map((c) => (
                <option key={c.id} value={c.id}>
                  {kn ? `${c.nameKn} (${c.nameEn})` : `${c.nameEn} (${c.nameKn})`}
                </option>
              ))}
            </Select>
          </Field>
          <Field id="district" label={t('prices.district')}>
            <Select
              id="district"
              value={districtId ?? ''}
              onChange={(e) => {
                setDistrictId(e.target.value ? Number(e.target.value) : undefined)
                setSelected(null)
              }}
            >
              <option value="">{t('prices.allDistricts')}</option>
              {districts.map((d) => (
                <option key={d.id} value={d.id}>
                  {kn ? d.nameKn : d.nameEn}
                </option>
              ))}
            </Select>
          </Field>
        </div>
      </Card>

      {anyDemo && (
        <Alert kind="warning">
          <span className="mr-2"><DemoBadge /></span>
          {t('prices.demoBanner')}
        </Alert>
      )}

      {data && data.rows.length > 0 && (
        <SpeakButton
          key={`${data.cropId}-${districtId ?? 'all'}`}
          build={(tt, l) => pricesSpeech(tt, l, { en: data.cropNameEn, kn: data.cropNameKn }, uniqueByMarket(data.rows))}
        />
      )}

      {prices.state.kind !== 'success' ? (
        <LoadingOrError kind={prices.state.kind} message={prices.state.kind === 'error' ? errorMessage(prices.state.error) : undefined} onRetry={prices.retry} />
      ) : data && data.rows.length === 0 ? (
        <Alert kind="info">{districtId ? t('prices.noPricesDistrict') : t('prices.noPrices')}</Alert>
      ) : (
        data && (
          <Card className="p-0 sm:p-0">
            {/* Phones: one card per market, modal price large */}
            <ul className="divide-y divide-stone-100 sm:hidden">
              <li className="px-5 pt-4 text-base font-semibold">
                {kn ? data.cropNameKn : data.cropNameEn} · <span className="font-normal text-stone-600">{t('prices.perQuintal')}</span>
              </li>
              {data.rows.map((r) => {
                const isSelected = selected?.marketId === r.marketId
                return (
                  <li key={`m-${r.marketId}-${r.variety}-${r.sourceCode}`} className={`space-y-2 px-5 py-4 ${isSelected ? 'bg-green-50' : ''}`}>
                    <div className="flex items-start justify-between gap-3">
                      <div>
                        <p className="font-semibold">{kn ? r.marketNameKn : r.marketNameEn}</p>
                        <p className="text-xs text-stone-500">{kn ? r.districtNameKn : r.districtNameEn} · {r.variety}</p>
                      </div>
                      {r.demo ? <DemoBadge /> : <span className="text-xs text-stone-600">{r.sourceCode}</span>}
                    </div>
                    <div className="flex items-end justify-between gap-3">
                      <div>
                        <p className="text-xs text-stone-500">{t('prices.modal')} *</p>
                        <p className="text-2xl font-semibold tabular-nums">{formatRupees(r.modalPrice)}</p>
                        <p className="text-sm tabular-nums text-stone-600">{t('prices.min')} {formatRupees(r.minPrice)} · {t('prices.max')} {formatRupees(r.maxPrice)}</p>
                      </div>
                      <div className="text-right">
                        <p className="text-sm">{formatDate(r.priceDate, i18n.language)}</p>
                        <AgeLabel row={r} />
                      </div>
                    </div>
                    <Button variant="secondary" className="min-h-9 w-full py-1 text-sm" onClick={() => setSelected(isSelected ? null : r)} aria-pressed={isSelected}>
                      {t('prices.showHistory')}
                    </Button>
                  </li>
                )
              })}
            </ul>
            <div className="hidden overflow-x-auto sm:block">
              <table className="w-full min-w-[760px] text-left text-sm">
                <caption className="px-5 pt-4 text-left text-base font-semibold">
                  {kn ? data.cropNameKn : data.cropNameEn} · <span className="font-normal text-stone-600">{t('prices.perQuintal')}</span>
                </caption>
                <thead>
                  <tr className="border-b border-stone-200 text-stone-600">
                    <th className="px-5 py-3 font-semibold">{t('prices.market')}</th>
                    <th className="px-3 py-3 font-semibold">{t('prices.variety')}</th>
                    <th className="px-3 py-3 font-semibold">{t('prices.date')}</th>
                    <th className="px-3 py-3 text-right font-semibold">{t('prices.min')}</th>
                    <th className="px-3 py-3 text-right font-semibold" title={t('prices.modalHelp')}>{t('prices.modal')} *</th>
                    <th className="px-3 py-3 text-right font-semibold">{t('prices.max')}</th>
                    <th className="px-3 py-3 text-right font-semibold">{t('prices.arrivals')}</th>
                    <th className="px-3 py-3 font-semibold">{t('prices.source')}</th>
                    <th className="px-5 py-3" />
                  </tr>
                </thead>
                <tbody>
                  {data.rows.map((r) => {
                    const isSelected = selected?.marketId === r.marketId
                    return (
                      <tr key={`${r.marketId}-${r.variety}-${r.sourceCode}`} className={`border-b border-stone-100 ${isSelected ? 'bg-green-50' : ''}`}>
                        <td className="px-5 py-3">
                          <p className="font-semibold">{kn ? r.marketNameKn : r.marketNameEn}</p>
                          <p className="text-xs text-stone-500">{kn ? r.districtNameKn : r.districtNameEn}</p>
                        </td>
                        <td className="px-3 py-3">{r.variety}</td>
                        <td className="px-3 py-3">
                          <p>{formatDate(r.priceDate, i18n.language)}</p>
                          <AgeLabel row={r} />
                        </td>
                        <td className="px-3 py-3 text-right tabular-nums">{formatRupees(r.minPrice)}</td>
                        <td className="px-3 py-3 text-right text-base font-semibold tabular-nums">{formatRupees(r.modalPrice)}</td>
                        <td className="px-3 py-3 text-right tabular-nums">{formatRupees(r.maxPrice)}</td>
                        <td className="px-3 py-3 text-right tabular-nums">{r.arrivalQuintal === null ? '–' : formatNumber(r.arrivalQuintal)}</td>
                        <td className="px-3 py-3">
                          {r.demo ? <DemoBadge /> : <span title={r.sourceName}>{r.sourceCode}</span>}
                        </td>
                        <td className="px-5 py-3 text-right">
                          <Button variant="ghost" className="min-h-9 px-3 py-1 text-sm" onClick={() => setSelected(isSelected ? null : r)} aria-pressed={isSelected}>
                            {t('prices.showHistory')}
                          </Button>
                        </td>
                      </tr>
                    )
                  })}
                </tbody>
              </table>
            </div>
            <div className="space-y-1 px-5 py-4 text-sm text-stone-600">
              <p>* {t('prices.modalHelp')}</p>
              {anyStale && <p>⚠ {t('prices.oldNote', { days: data.staleAfterDays })}</p>}
              <p>{t('prices.disclaimer')}</p>
            </div>
          </Card>
        )
      )}

      {selected && cropId !== null && (
        <>
          <PriceHistoryPanel cropId={cropId} marketId={selected.marketId} onClose={() => setSelected(null)} />
          <ForecastPanel key={`${cropId}-${selected.marketId}`} cropId={cropId} marketId={selected.marketId} />
        </>
      )}
    </div>
  )
}

/**
 * One row per market for reading aloud: a real price beats a DEMO price for the same market
 * (the same rule as the price map and the net-return calculator), then highest price first.
 */
function uniqueByMarket(rows: PriceRow[]) {
  const best = new Map<number, PriceRow>()
  for (const r of rows) {
    const b = best.get(r.marketId)
    if (!b || (b.demo && !r.demo) || (b.demo === r.demo && r.modalPrice > b.modalPrice)) best.set(r.marketId, r)
  }
  return [...best.values()]
    .sort((a, b) => b.modalPrice - a.modalPrice)
    .map((r) => ({ nameEn: r.marketNameEn, nameKn: r.marketNameKn, modal: r.modalPrice, daysOld: r.daysOld, demo: r.demo }))
}
