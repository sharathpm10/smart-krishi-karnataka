import { useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import type { EstimateRequest, EstimateResponse, MarketResult } from '../../lib/api'
import { formatDate, formatRupees } from '../../lib/format'
import { Alert, Card } from '../../components/ui'
import { DemoBadge } from '../prices/PricesPage'
import { SpeakButton } from '../../components/SpeakButton'
import { MarketMap, SHADES, bandOf, bands, type MapPoint } from '../../components/MarketMap'
import { MarketRainNote } from '../../components/Weather'

const signed = (n: number) => `${n >= 0 ? '+' : '−'}${formatRupees(Math.abs(n))}`

/** Ranked markets with a line-by-line calculation for each one. */
export function NetReturnResults({ result }: { result: EstimateResponse }) {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const r = result
  const best = r.results[0]
  const nearest = r.results.find((m) => m.marketId === r.nearestMarketId)
  const skippedTotal = r.skipped.noPriceRecently + r.skipped.tooFar + r.skipped.noRoad

  return (
    <div className="space-y-4">
      <h2 className="text-xl font-semibold sm:text-2xl">
        {t('netReturn.resultsTitle', { crop: kn ? r.cropNameKn : r.cropNameEn, q: r.quantityQuintal })}
      </h2>

      {r.anyDemo && (
        <Alert kind="warning">
          <span className="mr-2"><DemoBadge /></span>
          {t('netReturn.demoWarning')}
        </Alert>
      )}
      <Alert kind="info">
        {r.distanceMethod === 'OSRM_ROAD'
          ? t('netReturn.distanceOsrm')
          : r.osrmFailed
            ? t('netReturn.distanceOsrmFailed', { factor: r.roadFactor })
            : t('netReturn.distanceEstimate', { factor: r.roadFactor })}
      </Alert>

      {r.results.length === 0 ? (
        <Alert kind="info">{t('netReturn.noResults')}</Alert>
      ) : (
        <>
          {best && (
            <Card className="border-green-300 bg-green-50">
              <p className="text-sm font-semibold uppercase tracking-wide text-green-800">{t('netReturn.bestLabel')}</p>
              <p className="mt-1 text-2xl font-semibold">{kn ? best.marketNameKn : best.marketNameEn}</p>
              <p className="mt-1 text-lg">
                {t('netReturn.estimatedNet')}: <span className="font-semibold tabular-nums">{formatRupees(best.netReturn)}</span>{' '}
                <span className="text-stone-600">({formatRupees(best.netPerQuintal)}/{t('netReturn.quintal')})</span>
              </p>
              {nearest && nearest.marketId !== best.marketId && (
                <p className="mt-1 text-stone-700">
                  {t('netReturn.vsNearest', {
                    diff: formatRupees(best.differenceVsNearest),
                    market: kn ? nearest.marketNameKn : nearest.marketNameEn,
                    km: nearest.distanceKm,
                  })}
                </p>
              )}
              {nearest && nearest.marketId === best.marketId && <p className="mt-1 text-stone-700">{t('netReturn.bestIsNearest')}</p>}
              <MarketRainNote lat={best.latitude} lng={best.longitude} name={kn ? best.marketNameKn : best.marketNameEn} />
              <SpeakButton
                key={`${r.cropId}-${r.quantityQuintal}-${best.marketId}-${best.netReturn}`}
                className="mt-3"
                build={(tt, l) => {
                  const nm = (m: MarketResult) => (l === 'kn' ? m.marketNameKn : m.marketNameEn)
                  const parts = [
                    tt('speak.netBest', { crop: l === 'kn' ? r.cropNameKn : r.cropNameEn, q: r.quantityQuintal, market: nm(best), net: Math.round(best.netReturn), km: Math.round(best.distanceKm) }),
                  ]
                  if (nearest && nearest.marketId !== best.marketId)
                    parts.push(tt('speak.netVsNearest', { market: nm(nearest), diff: Math.round(best.differenceVsNearest) }))
                  if (nearest && nearest.marketId === best.marketId) parts.push(tt('speak.netBestIsNearest'))
                  if (r.anyDemo) parts.push(tt('speak.netDemo'))
                  parts.push(tt('speak.netEnd'))
                  return parts.join(' ')
                }}
              />
            </Card>
          )}
          <NetReturnMap result={r} />
          <ol className="space-y-3">
            {r.results.map((m, i) => (
              <ResultCard key={m.marketId} m={m} rank={i + 1} isNearest={m.marketId === r.nearestMarketId} a={r.assumptions} />
            ))}
          </ol>
        </>
      )}

      {skippedTotal > 0 && (
        <p className="text-sm text-stone-600">
          {t('netReturn.skipped', { old: r.skipped.noPriceRecently, far: r.skipped.tooFar, noRoad: r.skipped.noRoad, days: r.assumptions.maxPriceAgeDays, km: r.assumptions.maxDistanceKm })}
        </p>
      )}
      <Card>
        <h3 className="mb-2 font-semibold">{t('netReturn.honestyTitle')}</h3>
        <ul className="list-disc space-y-1 pl-5 text-sm text-stone-700">
          <li>{t('netReturn.honesty1')}</li>
          <li>{t('netReturn.honesty2')}</li>
          <li>{t('netReturn.honesty3')}</li>
        </ul>
      </Card>
    </div>
  )
}

function ResultCard({ m, rank, isNearest, a }: { m: MarketResult; rank: number; isNearest: boolean; a: EstimateRequest }) {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const [open, setOpen] = useState(false)
  const q = t('netReturn.quintal')

  const lines: [string, string, number][] = [
    [t('netReturn.lineGross'), `${a.quantityQuintal} ${q} × ${formatRupees(m.modalPrice)}`, m.grossValue],
    [t('netReturn.lineTransport'), t('netReturn.formulaTransport', { trips: m.trips, km: m.distanceKm, rate: a.transportRatePerKm }), -m.transportCost],
    [t('netReturn.lineLoading'), `${a.quantityQuintal} ${q} × ₹${a.loadingPerQuintal}`, -m.loadingCost],
    [t('netReturn.lineFee'), t('netReturn.formulaPercent', { p: a.marketFeePercent }), -m.marketFee],
    [t('netReturn.lineCommission'), t('netReturn.formulaPercent', { p: a.commissionPercent }), -m.commission],
    [t('netReturn.lineOther'), t('netReturn.formulaOther', { trips: m.trips, amount: a.otherCostsPerTrip }), -m.otherCosts],
  ]

  return (
    <li>
      <Card className={rank === 1 ? 'border-green-300' : ''}>
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="flex gap-3">
            <span className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-sm font-bold ${rank === 1 ? 'bg-green-700 text-white' : 'bg-stone-100 text-stone-700'}`}>
              {rank}
            </span>
            <div>
              <p className="text-lg font-semibold">
                {kn ? m.marketNameKn : m.marketNameEn}
                {isNearest && <span className="ml-2 rounded-full bg-sky-100 px-2 py-0.5 text-xs font-semibold text-sky-900">{t('netReturn.nearest')}</span>}
              </p>
              <p className="text-sm text-stone-600">
                {kn ? m.districtNameKn : m.districtNameEn} · {m.distanceKm} km{m.locationApproximate ? ` (${t('netReturn.approx')})` : ''}
              </p>
              <p className="mt-1 text-sm text-stone-600">
                {t('prices.modal')} {formatRupees(m.modalPrice)}/{q} · {formatDate(m.priceDate, i18n.language)} · {m.variety} ·{' '}
                {m.demo ? <DemoBadge /> : m.sourceCode}
              </p>
            </div>
          </div>
          <div className="text-right">
            <p className="text-xs text-stone-500">{t('netReturn.estimatedNet')}</p>
            <p className="text-2xl font-semibold tabular-nums">{formatRupees(m.netReturn)}</p>
            <p className="text-sm tabular-nums text-stone-600">{formatRupees(m.netPerQuintal)}/{q}</p>
            {!isNearest && (
              <p className={`text-sm font-semibold tabular-nums ${m.differenceVsNearest >= 0 ? 'text-green-800' : 'text-red-700'}`}>
                {signed(m.differenceVsNearest)} {t('netReturn.vsNearestShort')}
              </p>
            )}
          </div>
        </div>
        <p className="mt-3 text-sm text-stone-600">
          {t('netReturn.range', { low: formatRupees(m.netIfMinPrice), high: formatRupees(m.netIfMaxPrice) })}
        </p>
        <button type="button" onClick={() => setOpen((o) => !o)} aria-expanded={open} className="mt-2 text-sm font-semibold text-green-800 underline">
          {open ? t('netReturn.hideCalc') : t('netReturn.showCalc')}
        </button>
        {open && (
          <table className="mt-3 w-full max-w-xl text-sm">
            <tbody>
              {lines.map(([label, formula, value]) => (
                <tr key={label} className="border-b border-stone-100">
                  <td className="py-1.5 pr-3">
                    {label}
                    {formula && <span className="block text-xs text-stone-500">{formula}</span>}
                  </td>
                  <td className={`py-1.5 text-right tabular-nums ${value < 0 ? 'text-red-700' : ''}`}>{value < 0 ? `− ${formatRupees(-value)}` : formatRupees(Math.abs(value))}</td>
                </tr>
              ))}
              <tr className="font-semibold">
                <td className="py-2 pr-3">{t('netReturn.lineNet')}</td>
                <td className="py-2 text-right tabular-nums">{formatRupees(m.netReturn)}</td>
              </tr>
            </tbody>
          </table>
        )}
      </Card>
    </li>
  )
}

/** The ranked markets on a map: the farm, each market coloured by estimated net return, the best one starred. */
function NetReturnMap({ result: r }: { result: EstimateResponse }) {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const best = r.results[0]
  const cuts = useMemo(() => bands(r.results.map((m) => m.netReturn)), [r])
  const points = useMemo<MapPoint[]>(
    () =>
      r.results.map((m, i) => ({
        id: m.marketId,
        lat: m.latitude,
        lng: m.longitude,
        color: SHADES[bandOf(m.netReturn, cuts)],
        radius: i === 0 ? 12 : 9,
        dashed: m.demo,
        highlight: i === 0 ? `★ ${kn ? m.marketNameKn : m.marketNameEn}` : undefined,
        lines: [
          `${i + 1}. ${kn ? m.marketNameKn : m.marketNameEn}`,
          `${t('netReturn.estimatedNet')}: ${formatRupees(m.netReturn)}`,
          `${t('prices.modal')}: ${formatRupees(m.modalPrice)}/${t('netReturn.quintal')} · ${m.distanceKm} km`,
          ...(m.demo ? [t('priceMap.demoLine')] : []),
          ...(m.locationApproximate ? [t('priceMap.approxLine')] : []),
        ],
      })),
    [r, cuts, kn, t],
  )
  const origin = useMemo(
    () => ({ lat: r.assumptions.originLat, lng: r.assumptions.originLng, label: t('priceMap.yourPlace') }),
    [r, t],
  )
  if (!best) return null
  return (
    <Card className="space-y-3">
      <h3 className="font-semibold">{t('priceMap.netMapTitle')}</h3>
      <MarketMap points={points} origin={origin} lineTo={best.marketId} ariaLabel={t('priceMap.netMapTitle')} className="sm:h-[460px]" />
      <p className="text-sm text-stone-600">{t('priceMap.netMapNote')}</p>
    </Card>
  )
}

