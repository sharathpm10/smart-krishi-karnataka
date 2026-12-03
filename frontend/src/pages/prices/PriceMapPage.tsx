import { useCallback, useEffect, useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, type Crop, type MapMarket } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { formatDate, formatRupees } from '../../lib/format'
import { Alert, Button, Card, Field, Select, useErrorMessage } from '../../components/ui'
import { MarketMap, SHADES, bandOf, bands, type MapPoint } from '../../components/MarketMap'
import { LoadingOrError } from '../dashboards/DashboardParts'
import { DemoBadge } from './PricesPage'
import { SpeakButton, pricesSpeech } from '../../components/SpeakButton'

/** Price map: every APMC market on a map of Karnataka, coloured by its latest price for one crop. */
export function PriceMapPage() {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const errorMessage = useErrorMessage()

  const loadCrops = useCallback((s: AbortSignal) => api.crops(s), [])
  const crops = useApi(loadCrops)
  const [cropId, setCropId] = useState<number | null>(null)
  const [showEmpty, setShowEmpty] = useState(true)
  const [focusId, setFocusId] = useState<number | null>(null)

  useEffect(() => {
    if (crops.state.kind === 'success' && cropId === null) {
      const list = crops.state.data
      setCropId((list.find((c) => c.code === 'TOMATO') ?? list[0])?.id ?? null)
    }
  }, [crops.state, cropId])

  const loadMap = useCallback(
    (s: AbortSignal) => (cropId === null ? new Promise<never>(() => {}) : api.priceMap(cropId, s)),
    [cropId],
  )
  const map = useApi(loadMap)
  const data = map.state.kind === 'success' ? map.state.data : null

  const sortedCrops = useMemo<Crop[]>(() => {
    if (crops.state.kind !== 'success') return []
    return [...crops.state.data].sort((a, b) => (kn ? a.nameKn.localeCompare(b.nameKn, 'kn') : a.nameEn.localeCompare(b.nameEn)))
  }, [crops.state, kn])

  const withPrice = useMemo<MapMarket[]>(
    () => (data ? data.markets.filter((m) => m.price).sort((a, b) => b.price!.modalPrice - a.price!.modalPrice) : []),
    [data],
  )
  const cuts = useMemo(() => bands(withPrice.map((m) => m.price!.modalPrice)), [withPrice])
  const highestId = withPrice[0]?.marketId

  const name = (m: MapMarket) => (kn ? m.marketNameKn : m.marketNameEn)
  const district = (m: MapMarket) => (kn ? m.districtNameKn : m.districtNameEn)

  const points = useMemo<MapPoint[]>(() => {
    if (!data) return []
    return data.markets
      .filter((m) => m.price || showEmpty)
      .map((m) => {
        const p = m.price
        const lines = [name(m), district(m)]
        if (p) {
          lines.push(
            `${t('prices.modal')}: ${formatRupees(p.modalPrice)} ${t('priceMap.perQuintal')}`,
            `${t('prices.min')} ${formatRupees(p.minPrice)} · ${t('prices.max')} ${formatRupees(p.maxPrice)}`,
            `${formatDate(p.priceDate, i18n.language)} · ${p.daysOld <= 0 ? t('prices.today') : t('prices.oldBadge', { count: p.daysOld })}`,
            p.demo ? t('priceMap.demoLine') : `${t('prices.source')}: ${p.sourceName}`,
          )
        } else {
          lines.push(t('priceMap.noPriceLine'))
        }
        if (m.locationApproximate) lines.push(t('priceMap.approxLine'))
        return {
          id: m.marketId,
          lat: m.latitude,
          lng: m.longitude,
          color: p ? SHADES[bandOf(p.modalPrice, cuts)] : null,
          radius: p ? 9 : 5,
          dashed: p?.demo,
          warn: p?.stale,
          highlight: m.marketId === highestId ? `★ ${name(m)}` : undefined,
          lines,
        }
      })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [data, showEmpty, cuts, highestId, kn, t])

  if (crops.state.kind !== 'success')
    return <LoadingOrError kind={crops.state.kind} message={crops.state.kind === 'error' ? errorMessage(crops.state.error) : undefined} onRetry={crops.retry} />

  const anyDemo = withPrice.some((m) => m.price!.demo)
  const anyStale = withPrice.some((m) => m.price!.stale)
  const anyApprox = data?.markets.some((m) => m.locationApproximate) ?? false

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold sm:text-3xl">{t('priceMap.title')}</h1>
        <p className="mt-1 text-stone-600">{t('priceMap.intro')}</p>
      </div>

      <Card>
        <div className="grid gap-4 sm:grid-cols-2 sm:items-end">
          <Field id="map-crop" label={t('prices.crop')}>
            <Select id="map-crop" value={cropId ?? ''} onChange={(e) => { setCropId(Number(e.target.value)); setFocusId(null) }}>
              {sortedCrops.map((c) => (
                <option key={c.id} value={c.id}>{kn ? `${c.nameKn} (${c.nameEn})` : `${c.nameEn} (${c.nameKn})`}</option>
              ))}
            </Select>
          </Field>
          <label className="flex min-h-11 items-center gap-3 text-base">
            <input type="checkbox" className="h-5 w-5 accent-green-700" checked={showEmpty} onChange={(e) => setShowEmpty(e.target.checked)} />
            {t('priceMap.showEmpty')}
          </label>
        </div>
      </Card>

      {anyDemo && (
        <Alert kind="warning">
          <span className="mr-2"><DemoBadge /></span>
          {t('priceMap.demoBanner')}
        </Alert>
      )}

      {map.state.kind !== 'success' ? (
        <LoadingOrError kind={map.state.kind} message={map.state.kind === 'error' ? errorMessage(map.state.error) : undefined} onRetry={map.retry} />
      ) : (
        data && (
          <>
            {withPrice.length === 0 && <Alert kind="info">{t('priceMap.noPrices')}</Alert>}
            <Card className="space-y-4">
              <MarketMap points={points} focusId={focusId} ariaLabel={t('priceMap.mapLabel', { crop: kn ? data.cropNameKn : data.cropNameEn })} />
              <div className="flex flex-wrap items-center gap-x-5 gap-y-2 text-sm text-stone-700" aria-label={t('priceMap.legend')}>
                {cuts.length > 0 &&
                  SHADES.map((c, i) => {
                    const lo = i === 0 ? null : cuts[i - 1]
                    const hi = i < cuts.length ? cuts[i] : null
                    const text = lo === null ? `< ${formatRupees(hi!)}` : hi === null ? `≥ ${formatRupees(lo)}` : `${formatRupees(lo)} – ${formatRupees(hi)}`
                    return (
                      <span key={c} className="inline-flex items-center gap-2">
                        <span className="inline-block h-4 w-4 rounded-full border border-green-900" style={{ background: c }} />
                        {text}
                      </span>
                    )
                  })}
                <span className="inline-flex items-center gap-2">
                  <span className="inline-block h-3 w-3 rounded-full border border-stone-500 bg-white" />
                  {t('priceMap.legendNoPrice')}
                </span>
                {anyStale && (
                  <span className="inline-flex items-center gap-2">
                    <span className="inline-block h-4 w-4 rounded-full border-[3px] border-amber-600" />
                    {t('priceMap.legendOld', { days: data.staleAfterDays })}
                  </span>
                )}
                {anyDemo && (
                  <span className="inline-flex items-center gap-2">
                    <span className="inline-block h-4 w-4 rounded-full border-2 border-dashed border-green-900" />
                    {t('priceMap.legendDemo')}
                  </span>
                )}
                {highestId !== undefined && <span>★ {t('priceMap.legendHighest')}</span>}
              </div>
              <div className="space-y-1 text-sm text-stone-600">
                <p>{t('priceMap.colourNote')}</p>
                <p>{t('priceMap.notNetNote')} <Link to="/net-return" className="font-semibold text-green-800 underline">{t('priceMap.openNetReturn')}</Link></p>
                {anyApprox && <p>{t('priceMap.approxNote')}</p>}
                {data.marketsWithoutLocation > 0 && <p>{t('priceMap.noLocation', { count: data.marketsWithoutLocation })}</p>}
              </div>
            </Card>

            {withPrice.length > 0 && (
              <Card className="p-0 sm:p-0">
                <h2 className="px-5 pt-4 text-lg font-semibold">
                  {t('priceMap.listTitle', { crop: kn ? data.cropNameKn : data.cropNameEn, count: withPrice.length, total: data.markets.length })}
                </h2>
                <SpeakButton
                  key={data.cropId}
                  className="px-5 pt-3"
                  build={(tt, l) =>
                    pricesSpeech(tt, l, { en: data.cropNameEn, kn: data.cropNameKn },
                      withPrice.map((m) => ({ nameEn: m.marketNameEn, nameKn: m.marketNameKn, modal: m.price!.modalPrice, daysOld: m.price!.daysOld, demo: m.price!.demo })))
                  }
                />
                <ol className="divide-y divide-stone-100">
                  {withPrice.map((m, i) => (
                    <li key={m.marketId} className="flex flex-wrap items-center justify-between gap-3 px-5 py-3">
                      <div className="flex items-center gap-3">
                        <span className="w-6 text-right text-sm tabular-nums text-stone-500">{i + 1}.</span>
                        <span className="inline-block h-4 w-4 shrink-0 rounded-full border border-green-900" style={{ background: SHADES[bandOf(m.price!.modalPrice, cuts)] }} />
                        <div>
                          <p className="font-semibold">{name(m)}</p>
                          <p className="text-xs text-stone-500">
                            {district(m)} · {formatDate(m.price!.priceDate, i18n.language)}
                            {m.price!.stale && <span className="ml-1 font-semibold text-amber-800">⚠ {t('prices.oldBadge', { count: m.price!.daysOld })}</span>}
                          </p>
                        </div>
                      </div>
                      <div className="flex items-center gap-3">
                        {m.price!.demo && <DemoBadge />}
                        <span className="text-lg font-semibold tabular-nums">{formatRupees(m.price!.modalPrice)}</span>
                        <Button variant="ghost" className="min-h-9 px-3 py-1 text-sm" onClick={() => { setFocusId(null); setTimeout(() => setFocusId(m.marketId)); window.scrollTo({ top: 0, behavior: 'smooth' }) }}>
                          {t('priceMap.showOnMap')}
                        </Button>
                      </div>
                    </li>
                  ))}
                </ol>
                <p className="px-5 py-4 text-sm text-stone-600">{t('prices.disclaimer')}</p>
              </Card>
            )}
          </>
        )
      )}
    </div>
  )
}
