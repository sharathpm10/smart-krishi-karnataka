import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import type { HistoryPoint } from '../../lib/api'
import { formatDate, formatRupees } from '../../lib/format'

/**
 * Line chart of the modal price, with a light band from min to max price.
 * One series only, so the title names it (no legend box). Hover or tap a day to see its numbers.
 * The same numbers are always shown in the table under the chart.
 */
const W = 640
const H = 240
const PAD = { top: 16, right: 16, bottom: 32, left: 64 }
const LINE = '#15803d' // green-700
const BAND = '#dcfce7' // green-100
const GRID = '#e7e5e4' // stone-200
const INK_MUTED = '#57534e' // stone-600

function dayNumber(iso: string): number {
  const [y, m, d] = iso.split('-').map(Number)
  return Date.UTC(y, m - 1, d) / 86_400_000
}

function niceTicks(min: number, max: number, count = 4): number[] {
  const span = max - min || max || 1
  const raw = span / count
  const pow = 10 ** Math.floor(Math.log10(raw))
  const step = [1, 2, 2.5, 5, 10].map((s) => s * pow).find((s) => s >= raw) ?? raw
  const start = Math.floor(min / step) * step
  const end = Math.ceil(max / step) * step // the top tick is always at or above the highest price
  const ticks: number[] = []
  for (let v = start; v <= end + step * 0.001; v += step) ticks.push(v)
  return ticks
}

export function PriceChart({ points }: { points: HistoryPoint[] }) {
  const { i18n } = useTranslation()
  const [hover, setHover] = useState<number | null>(null)
  if (points.length === 0) return null

  const days = points.map((p) => dayNumber(p.priceDate))
  const d0 = Math.min(...days)
  const d1 = Math.max(...days)
  const ticks = niceTicks(Math.min(...points.map((p) => p.minPrice)), Math.max(...points.map((p) => p.maxPrice)))
  const yMin = ticks[0]
  const yMax = ticks[ticks.length - 1]

  const x = (day: number) => PAD.left + (d1 === d0 ? (W - PAD.left - PAD.right) / 2 : ((day - d0) / (d1 - d0)) * (W - PAD.left - PAD.right))
  const y = (v: number) => PAD.top + (1 - (v - yMin) / (yMax - yMin || 1)) * (H - PAD.top - PAD.bottom)

  const xs = days.map(x)
  const band = [
    ...points.map((p, i) => `${xs[i]},${y(p.maxPrice)}`),
    ...points.map((p, i) => `${xs[i]},${y(p.minPrice)}`).reverse(),
  ].join(' ')
  const line = points.map((p, i) => `${i === 0 ? 'M' : 'L'}${xs[i]},${y(p.modalPrice)}`).join(' ')
  const labelIdx = Array.from(new Set([0, Math.floor((points.length - 1) / 2), points.length - 1]))
  const h = hover === null ? null : points[hover]

  return (
    <div className="relative">
      <svg viewBox={`0 0 ${W} ${H}`} className="h-auto w-full" role="img" aria-hidden="true" onMouseLeave={() => setHover(null)}>
        {ticks.map((t) => (
          <g key={t}>
            <line x1={PAD.left} x2={W - PAD.right} y1={y(t)} y2={y(t)} stroke={GRID} strokeWidth={1} />
            <text x={PAD.left - 8} y={y(t)} textAnchor="end" dominantBaseline="middle" fontSize={12} fill={INK_MUTED}>
              {formatRupees(t)}
            </text>
          </g>
        ))}
        {labelIdx.map((i) => (
          <text key={i} x={xs[i]} y={H - 10} textAnchor={i === 0 && points.length > 1 ? 'start' : i === points.length - 1 && points.length > 1 ? 'end' : 'middle'} fontSize={12} fill={INK_MUTED}>
            {formatDate(points[i].priceDate, i18n.language, false)}
          </text>
        ))}
        {points.length > 1 && <polygon points={band} fill={BAND} />}
        {hover !== null && <line x1={xs[hover]} x2={xs[hover]} y1={PAD.top} y2={H - PAD.bottom} stroke={INK_MUTED} strokeWidth={1} strokeDasharray="3 3" />}
        <path d={line} fill="none" stroke={LINE} strokeWidth={2} strokeLinejoin="round" strokeLinecap="round" />
        {points.map((p, i) => (
          <circle key={p.priceDate} cx={xs[i]} cy={y(p.modalPrice)} r={hover === i ? 6 : 4} fill={LINE} stroke="#fff" strokeWidth={2} />
        ))}
        {/* Wide invisible hit areas, bigger than the dots, so hovering and tapping is easy */}
        {points.map((p, i) => {
          const left = i === 0 ? PAD.left : (xs[i - 1] + xs[i]) / 2
          const right = i === points.length - 1 ? W - PAD.right : (xs[i] + xs[i + 1]) / 2
          return (
            <rect
              key={`hit-${p.priceDate}`}
              x={left}
              y={PAD.top}
              width={Math.max(right - left, 8)}
              height={H - PAD.top - PAD.bottom}
              fill="transparent"
              onMouseEnter={() => setHover(i)}
              onClick={() => setHover(i)}
            />
          )
        })}
      </svg>
      {h && hover !== null && (
        <div
          className="pointer-events-none absolute top-2 rounded-lg border border-stone-200 bg-white px-3 py-2 text-sm shadow-md"
          style={{ left: `${(xs[hover] / W) * 100}%`, transform: xs[hover] > W / 2 ? 'translateX(calc(-100% - 8px))' : 'translateX(8px)' }}
        >
          <p className="font-semibold">{formatDate(h.priceDate, i18n.language)}</p>
          <p className="tabular-nums">{formatRupees(h.modalPrice)}</p>
          <p className="tabular-nums text-stone-600">{formatRupees(h.minPrice)} – {formatRupees(h.maxPrice)}</p>
          {h.demo && <p className="mt-1 inline-block rounded bg-amber-100 px-1.5 text-xs font-bold text-amber-900">DEMO</p>}
        </div>
      )}
    </div>
  )
}
