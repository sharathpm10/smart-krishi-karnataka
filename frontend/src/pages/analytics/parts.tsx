import { useState, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { downloadReport, ApiError, type CropDeals, type DayPoint } from '../../lib/api'
import { formatDate, formatNumber, formatQuantity, formatRupees } from '../../lib/format'
import { Alert, Button, Card, useErrorMessage } from '../../components/ui'

export const PERIODS = [7, 30, 90]

export function PeriodButtons({ days, onChange }: { days: number; onChange: (d: number) => void }) {
  const { t } = useTranslation()
  return (
    <div className="flex flex-wrap gap-2" role="group" aria-label={t('analytics.period')}>
      {PERIODS.map((d) => (
        <Button key={d} variant={days === d ? 'primary' : 'secondary'} onClick={() => onChange(d)} aria-pressed={days === d}>
          {t('analytics.lastDays', { count: d })}
        </Button>
      ))}
    </div>
  )
}

/** One headline number. */
export function StatTile({ label, value, hint }: { label: string; value: ReactNode; hint?: ReactNode }) {
  return (
    <div className="rounded-2xl border border-stone-200 bg-white p-4 shadow-sm">
      <p className="text-sm text-stone-500">{label}</p>
      <p className="mt-1 text-2xl font-semibold tabular-nums text-stone-900">{value}</p>
      {hint && <p className="mt-1 text-xs text-stone-500">{hint}</p>}
    </div>
  )
}

export function TileGrid({ children }: { children: ReactNode }) {
  return <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">{children}</div>
}

const W = 720
const H = 200
const PAD = { top: 12, right: 8, bottom: 26, left: 76 }

/** "Nice" upper bound for the y axis: 1, 2 or 5 times a power of ten. */
function niceMax(v: number): number {
  if (v <= 0) return 1
  const p = 10 ** Math.floor(Math.log10(v))
  return [1, 2, 5, 10].map((m) => m * p).find((x) => x >= v) ?? 10 * p
}

/** Bar with a 4px rounded top, flat on the baseline. */
function barPath(x: number, y: number, w: number, h: number): string {
  const r = Math.min(4, w / 2, h)
  return `M${x},${y + h}V${y + r}Q${x},${y} ${x + r},${y}H${x + w - r}Q${x + w},${y} ${x + w},${y + r}V${y + h}Z`
}

/**
 * Orders (or their value) per day: one series, one colour, so no legend; the title names it.
 * Hover or focus a bar for the exact numbers; "Show as table" gives the same data as text.
 */
export function DailyBars({ points, metric }: { points: DayPoint[]; metric: 'orders' | 'value' }) {
  const { t, i18n } = useTranslation()
  const [active, setActive] = useState<number | null>(null)
  const values = points.map((p) => (metric === 'orders' ? p.orders : p.value))
  const max = niceMax(Math.max(...values, 0))
  const plotW = W - PAD.left - PAD.right
  const plotH = H - PAD.top - PAD.bottom
  const slot = plotW / Math.max(points.length, 1)
  const gap = 2
  const barW = Math.max(1, slot - gap)
  const fmt = (v: number) => (metric === 'orders' ? formatNumber(v) : formatRupees(v))
  const ticks = [0, max / 2, max]
  const labelIdx = new Set([0, Math.floor((points.length - 1) / 2), points.length - 1])
  const a = active === null ? null : points[active]

  return (
    <div>
      <div className="relative">
        <svg viewBox={`0 0 ${W} ${H}`} className="h-auto w-full" role="img"
          aria-label={metric === 'orders' ? t('analytics.ordersPerDay') : t('analytics.valuePerDay')}
          onMouseLeave={() => setActive(null)}>
          {ticks.map((v) => {
            const y = PAD.top + plotH - (v / max) * plotH
            return (
              <g key={v}>
                <line x1={PAD.left} x2={W - PAD.right} y1={y} y2={y} stroke="#e7e5e4" strokeWidth={1} />
                <text x={PAD.left - 6} y={y + 4} textAnchor="end" fontSize={11} fill="#78716c">
                  {metric === 'orders' ? formatNumber(v) : formatRupees(v)}
                </text>
              </g>
            )
          })}
          {points.map((p, i) => {
            const v = values[i]
            const h = (v / max) * plotH
            const x = PAD.left + i * slot + gap / 2
            return (
              <g key={p.date}>
                {/* hit target: the whole column, taller and wider than the bar */}
                <rect x={PAD.left + i * slot} y={PAD.top} width={slot} height={plotH} fill="transparent"
                  tabIndex={0} aria-label={`${formatDate(p.date, i18n.language)}: ${fmt(v)}`}
                  onMouseEnter={() => setActive(i)} onFocus={() => setActive(i)} onBlur={() => setActive(null)} />
                {v > 0 && (
                  <path d={barPath(x, PAD.top + plotH - h, barW, h)} fill={active === i ? '#14532d' : '#15803d'} pointerEvents="none" />
                )}
                {labelIdx.has(i) && (
                  <text x={x + barW / 2} y={H - 8} textAnchor={i === 0 ? 'start' : i === points.length - 1 ? 'end' : 'middle'} fontSize={11} fill="#78716c">
                    {formatDate(p.date, i18n.language, false)}
                  </text>
                )}
              </g>
            )
          })}
          <line x1={PAD.left} x2={W - PAD.right} y1={PAD.top + plotH} y2={PAD.top + plotH} stroke="#a8a29e" strokeWidth={1} />
        </svg>
        {a && active !== null && (
          <div className="pointer-events-none absolute top-0 rounded-lg border border-stone-200 bg-white px-3 py-2 text-xs shadow-md"
            style={{ left: `${Math.min(80, Math.max(0, ((PAD.left + active * slot) / W) * 100 - 8))}%` }}>
            <p className="font-semibold text-stone-900">{formatDate(a.date, i18n.language)}</p>
            <p className="text-stone-700">{t('analytics.tipOrders', { count: a.orders })}</p>
            <p className="text-stone-700">{formatRupees(a.value)}</p>
          </div>
        )}
      </div>
      <details className="mt-2 text-sm">
        <summary className="cursor-pointer font-semibold text-green-800">{t('analytics.showTable')}</summary>
        <div className="mt-2 max-h-64 overflow-y-auto">
          <table className="w-full text-left">
            <thead className="text-stone-500"><tr><th className="py-1">{t('forecast.date')}</th><th className="py-1 text-right">{t('analytics.orders')}</th><th className="py-1 text-right">{t('analytics.value')}</th></tr></thead>
            <tbody className="divide-y divide-stone-100">
              {points.filter((p) => p.orders > 0).map((p) => (
                <tr key={p.date}><td className="py-1">{formatDate(p.date, i18n.language)}</td><td className="py-1 text-right tabular-nums">{p.orders}</td><td className="py-1 text-right tabular-nums">{formatRupees(p.value)}</td></tr>
              ))}
            </tbody>
          </table>
          {points.every((p) => p.orders === 0) && <p className="text-stone-500">{t('analytics.noOrders')}</p>}
        </div>
      </details>
    </div>
  )
}

/** Deals per crop, with the share of value as a thin bar and the market comparison. */
export function CropTable({ rows, priceLabel }: { rows: CropDeals[]; priceLabel: string }) {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  if (rows.length === 0) return <p className="text-stone-600">{t('analytics.noOrders')}</p>
  const top = Math.max(...rows.map((r) => r.value))
  return (
    <div className="overflow-x-auto">
      <table className="w-full min-w-[640px] text-left text-sm">
        <thead className="border-b border-stone-200 text-stone-500">
          <tr>
            <th className="py-2 pr-3">{t('prices.crop')}</th>
            <th className="py-2 pr-3 text-right">{t('analytics.orders')}</th>
            <th className="py-2 pr-3 text-right">{t('analytics.quantity')}</th>
            <th className="py-2 pr-3">{t('analytics.value')}</th>
            <th className="py-2 pr-3 text-right">{priceLabel}</th>
            <th className="py-2 text-right">{t('analytics.marketAvg')}</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-stone-100">
          {rows.map((r) => (
            <tr key={r.cropNameEn}>
              <td className="py-2 pr-3 font-semibold">{kn ? r.cropNameKn : r.cropNameEn}</td>
              <td className="py-2 pr-3 text-right tabular-nums">{r.orders}</td>
              <td className="py-2 pr-3 text-right tabular-nums">{formatQuantity(r.quantity)} q</td>
              <td className="py-2 pr-3">
                <div className="flex items-center gap-2">
                  <div className="h-2 w-24 rounded-full bg-stone-100" aria-hidden="true">
                    <div className="h-2 rounded-full bg-green-700" style={{ width: `${Math.max(4, (r.value / top) * 100)}%` }} />
                  </div>
                  <span className="tabular-nums">{formatRupees(r.value)}</span>
                </div>
              </td>
              <td className="py-2 pr-3 text-right tabular-nums">{formatRupees(r.avgPrice)}/q</td>
              <td className="py-2 text-right tabular-nums">
                {r.marketAvgPrice === null ? (
                  <span className="text-stone-400">{t('analytics.noMarketPrice')}</span>
                ) : (
                  <>
                    {formatRupees(r.marketAvgPrice)}
                    {r.marketPriceBasis !== 'REAL' && <span className="ml-1 rounded bg-amber-100 px-1 text-xs font-semibold text-amber-900">DEMO</span>}
                    <span className="ml-2 text-stone-600">({r.diffPercent! > 0 ? '+' : ''}{r.diffPercent}%)</span>
                  </>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      <p className="mt-2 text-xs text-stone-500">{t('analytics.marketAvgNote')}</p>
    </div>
  )
}

/** A button that downloads a CSV report with the login token. */
export function ReportButton({ path, label }: { path: string; label: string }) {
  const errorMessage = useErrorMessage()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  return (
    <div>
      <Button variant="secondary" disabled={busy} onClick={async () => {
        setBusy(true)
        setError(null)
        try {
          await downloadReport(path)
        } catch (e) {
          setError(e instanceof ApiError ? errorMessage(e) : String(e))
        } finally {
          setBusy(false)
        }
      }}>⬇ {label}</Button>
      {error && <div className="mt-2"><Alert kind="error">{error}</Alert></div>}
    </div>
  )
}

export function Section({ title, children, note }: { title: string; children: ReactNode; note?: ReactNode }) {
  return (
    <Card>
      <h2 className="text-lg font-semibold">{title}</h2>
      {note && <p className="mt-1 text-sm text-stone-500">{note}</p>}
      <div className="mt-4">{children}</div>
    </Card>
  )
}
