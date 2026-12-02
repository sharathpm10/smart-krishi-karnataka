import { useCallback, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, type Forecast } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { formatDate, formatRupees } from '../../lib/format'
import { Alert, Button, Card, useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'

const HORIZONS = [3, 7, 14]

/** Short-term price forecast for one crop in one market, with its accuracy on past data. */
export function ForecastPanel({ cropId, marketId }: { cropId: number; marketId: number }) {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const errorMessage = useErrorMessage()
  const [horizon, setHorizon] = useState(7)
  const load = useCallback((s: AbortSignal) => api.forecast(cropId, marketId, horizon, s), [cropId, marketId, horizon])
  const { state, retry } = useApi(load)

  return (
    <Card>
      <div className="mb-3 flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold">{t('forecast.title')}</h2>
          {state.kind === 'success' && (
            <p className="text-sm text-stone-600">{kn ? `${state.data.cropNameKn} · ${state.data.marketNameKn}` : `${state.data.cropNameEn} · ${state.data.marketNameEn}`}</p>
          )}
        </div>
        <div className="flex gap-2" role="group" aria-label={t('forecast.horizon')}>
          {HORIZONS.map((h) => (
            <Button key={h} variant={horizon === h ? 'primary' : 'secondary'} className="min-h-9 px-3 py-1 text-sm" onClick={() => setHorizon(h)}>
              {t('forecast.days', { n: h })}
            </Button>
          ))}
        </div>
      </div>

      {state.kind !== 'success' ? (
        <LoadingOrError kind={state.kind} message={state.kind === 'error' ? errorMessage(state.error) : undefined} onRetry={retry} />
      ) : !state.data.ok ? (
        <Alert kind="info">{t('forecast.notEnough', { have: state.data.pointsUsed ?? 0, need: state.data.minPoints ?? 14 })}</Alert>
      ) : (
        <ForecastBody f={state.data} />
      )}
    </Card>
  )
}

function ForecastBody({ f }: { f: Forecast }) {
  const { t, i18n } = useTranslation()
  const days = f.forecast ?? []
  const best = f.backtest?.find((b) => b.model === f.model)
  const lastDay = days[days.length - 1]
  return (
    <div className="space-y-4">
      {f.demoDaysUsed > 0 && (
        <Alert kind="warning">{t('forecast.demoWarning', { demo: f.demoDaysUsed, total: f.demoDaysUsed + f.realDaysUsed })}</Alert>
      )}
      {(f.daysSinceLastObservation ?? 0) > 3 && (
        <Alert kind="warning">{t('forecast.oldData', { n: f.daysSinceLastObservation })}</Alert>
      )}

      {lastDay && (
        <p className="text-lg">
          {t('forecast.headline', { date: formatDate(lastDay.date, i18n.language, false) })}{' '}
          <strong className="tabular-nums">{formatRupees(lastDay.price)}</strong>{' '}
          <span className="text-stone-600">({t('forecast.range', { low: formatRupees(lastDay.low), high: formatRupees(lastDay.high) })})</span>
        </p>
      )}

      <ForecastChart f={f} />

      <div className="overflow-x-auto">
        <table className="w-full min-w-[420px] text-left text-sm">
          <thead className="border-b border-stone-200 text-stone-500">
            <tr>
              <th className="py-2 pr-3">{t('forecast.date')}</th>
              <th className="py-2 pr-3 text-right">{t('forecast.expected')}</th>
              <th className="py-2 text-right">{t('forecast.likelyRange')}</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-stone-100 tabular-nums">
            {days.map((d) => (
              <tr key={d.date}>
                <td className="py-1.5 pr-3">{formatDate(d.date, i18n.language)}</td>
                <td className="py-1.5 pr-3 text-right font-semibold">{formatRupees(d.price)}</td>
                <td className="py-1.5 text-right">{formatRupees(d.low)} – {formatRupees(d.high)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <details className="rounded-xl bg-stone-50 p-3 text-sm">
        <summary className="cursor-pointer font-semibold text-green-800">{t('forecast.howTitle')}</summary>
        <p className="mt-2">{t('forecast.howText', { n: f.pointsUsed, model: t(`forecast.models.${f.model}`) })}</p>
        <table className="mt-2 w-full max-w-lg text-left">
          <thead className="text-stone-500">
            <tr>
              <th className="py-1 pr-3">{t('forecast.model')}</th>
              <th className="py-1 pr-3 text-right">{t('forecast.mae')}</th>
              <th className="py-1 pr-3 text-right">{t('forecast.mape')}</th>
              <th className="py-1 text-right">{t('forecast.tested')}</th>
            </tr>
          </thead>
          <tbody className="tabular-nums">
            {f.backtest?.map((b) => (
              <tr key={b.model} className={b.model === f.model ? 'font-semibold text-green-900' : ''}>
                <td className="py-1 pr-3">{t(`forecast.models.${b.model}`)}{b.model === f.model ? ' ✓' : ''}</td>
                <td className="py-1 pr-3 text-right">{formatRupees(b.mae)}</td>
                <td className="py-1 pr-3 text-right">{b.mape}%</td>
                <td className="py-1 text-right">{b.tested}</td>
              </tr>
            ))}
          </tbody>
        </table>
        {best && <p className="mt-2">{t('forecast.accuracy', { mae: formatRupees(best.mae), mape: best.mape })}</p>}
        <p className="mt-2 text-stone-600">{t('forecast.sources', { sources: f.sources.join(', ') })}</p>
      </details>
      <p className="text-sm text-stone-600">{t('forecast.disclaimer')}</p>
    </div>
  )
}

/** Last 30 observed prices (solid) and the forecast (dashed) with its likely range (shaded). */
function ForecastChart({ f }: { f: Forecast }) {
  const { t, i18n } = useTranslation()
  const hist = f.history.slice(-30)
  const fc = f.forecast ?? []
  if (hist.length === 0 || fc.length === 0) return null
  const all = [...hist.map((h) => h.date), ...fc.map((d) => d.date)]
  const day = (iso: string) => Date.UTC(+iso.slice(0, 4), +iso.slice(5, 7) - 1, +iso.slice(8, 10)) / 86400000
  const x0 = day(all[0])
  const x1 = day(all[all.length - 1])
  const values = [...hist.map((h) => h.price), ...fc.flatMap((d) => [d.low, d.high])]
  const lo = Math.min(...values) * 0.97
  const hi = Math.max(...values) * 1.03
  const W = 640
  const H = 220
  const P = { l: 56, r: 12, t: 12, b: 28 }
  const X = (iso: string) => P.l + ((day(iso) - x0) / Math.max(1, x1 - x0)) * (W - P.l - P.r)
  const Y = (v: number) => P.t + (1 - (v - lo) / (hi - lo || 1)) * (H - P.t - P.b)
  const last = hist[hist.length - 1]
  const histPath = hist.map((h, i) => `${i ? 'L' : 'M'}${X(h.date).toFixed(1)},${Y(h.price).toFixed(1)}`).join(' ')
  const fcPath = [`M${X(last.date).toFixed(1)},${Y(last.price).toFixed(1)}`, ...fc.map((d) => `L${X(d.date).toFixed(1)},${Y(d.price).toFixed(1)}`)].join(' ')
  const band = [
    `M${X(last.date)},${Y(last.price)}`,
    ...fc.map((d) => `L${X(d.date)},${Y(d.high)}`),
    ...[...fc].reverse().map((d) => `L${X(d.date)},${Y(d.low)}`),
    'Z',
  ].join(' ')
  const ticks = [lo, (lo + hi) / 2, hi]
  return (
    <figure>
      <svg viewBox={`0 0 ${W} ${H}`} className="w-full" role="img" aria-label={t('forecast.chartLabel')}>
        {ticks.map((v) => (
          <g key={v}>
            <line x1={P.l} x2={W - P.r} y1={Y(v)} y2={Y(v)} stroke="#e7e5e4" />
            <text x={P.l - 6} y={Y(v) + 4} textAnchor="end" fontSize="11" fill="#78716c">{formatRupees(Math.round(v))}</text>
          </g>
        ))}
        <path d={band} fill="#bbf7d0" opacity="0.6" />
        <path d={histPath} fill="none" stroke="#15803d" strokeWidth="2.5" />
        <path d={fcPath} fill="none" stroke="#15803d" strokeWidth="2.5" strokeDasharray="6 5" />
        <line x1={X(last.date)} x2={X(last.date)} y1={P.t} y2={H - P.b} stroke="#a8a29e" strokeDasharray="2 3" />
        <text x={P.l} y={H - 8} fontSize="11" fill="#78716c">{formatDate(all[0], i18n.language, false)}</text>
        <text x={X(last.date)} y={H - 8} fontSize="11" fill="#78716c" textAnchor="middle">{formatDate(last.date, i18n.language, false)}</text>
        <text x={W - P.r} y={H - 8} fontSize="11" fill="#78716c" textAnchor="end">{formatDate(all[all.length - 1], i18n.language, false)}</text>
      </svg>
      <figcaption className="flex flex-wrap gap-4 text-xs text-stone-600">
        <span>━ {t('forecast.legendObserved')}</span>
        <span>╌ {t('forecast.legendForecast')}</span>
        <span><span className="inline-block h-2 w-4 bg-green-200 align-middle" /> {t('forecast.legendRange')}</span>
      </figcaption>
    </figure>
  )
}
