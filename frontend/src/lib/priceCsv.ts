/**
 * Helpers for the admin price upload: the empty template and a DEMO sample file.
 * The DEMO file is generated in the browser with made-up prices for the last 60 days,
 * so its dates are always recent. It must only be uploaded with the DEMO source.
 */
export const CSV_HEADER = 'price_date,market_code,crop_code,variety,min_price,max_price,modal_price,arrival_quintal'

export function templateCsv(): string {
  return `${CSV_HEADER}\n`
}

// Made-up starting prices (Rs per quintal). NOT real market data.
const DEMO_SERIES: { market: string; crop: string; variety: string; base: number }[] = [
  { market: 'KLR-APMC', crop: 'TOMATO', variety: 'Local', base: 1200 },
  { market: 'CBP-APMC', crop: 'TOMATO', variety: 'Local', base: 1100 },
  { market: 'BLR-APMC', crop: 'TOMATO', variety: 'Hybrid', base: 1400 },
  { market: 'MYS-APMC', crop: 'TOMATO', variety: 'Local', base: 1250 },
  { market: 'BLR-APMC', crop: 'ONION', variety: 'Big', base: 2100 },
  { market: 'HBL-APMC', crop: 'ONION', variety: 'Local', base: 1900 },
  { market: 'CTA-APMC', crop: 'ONION', variety: 'Local', base: 1850 },
  { market: 'MDY-APMC', crop: 'RAGI', variety: 'Local', base: 3900 },
  { market: 'TMK-APMC', crop: 'RAGI', variety: 'Local', base: 3800 },
  { market: 'HSN-APMC', crop: 'RAGI', variety: 'Local', base: 3850 },
  { market: 'DVG-APMC', crop: 'MAIZE', variety: 'Hybrid', base: 2150 },
  { market: 'SMG-APMC', crop: 'MAIZE', variety: 'Hybrid', base: 2100 },
  { market: 'RNR-APMC', crop: 'MAIZE', variety: 'Hybrid', base: 2050 },
]

const round10 = (v: number) => Math.round(v / 10) * 10

function daysAgo(n: number): Date {
  const d = new Date()
  d.setDate(d.getDate() - n)
  return d
}

function iso(d: Date): string {
  const pad = (x: number) => String(x).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

/** Same made-up "noise" for the same day and series every time (so re-uploads give the same numbers). */
function noise(day: number, i: number): number {
  const x = Math.sin(day * 12.9898 + i * 78.233) * 43758.5453
  return x - Math.floor(x) - 0.5 // -0.5 .. 0.5
}

/**
 * 60 days by default, enough for the Phase 6 forecast (it needs at least 14 days) and its
 * accuracy check. Each series = slow waves + small day-to-day noise. ALL MADE UP.
 */
export function demoCsv(days = 60): string {
  const lines = [CSV_HEADER]
  DEMO_SERIES.forEach((s, i) => {
    for (let n = days - 1; n >= 0; n--) {
      const date = daysAgo(n)
      const day = Math.floor(Date.UTC(date.getFullYear(), date.getMonth(), date.getDate()) / 86400000)
      const wave = Math.sin(day / 9 + i) * 0.1 + Math.cos(day / 23 + i * 2) * 0.06 + noise(day, i) * 0.06
      const modal = round10(s.base * (1 + wave))
      const min = round10(modal * 0.85)
      const max = round10(modal * 1.12)
      const arrival = Math.round(80 + 40 * (1 + Math.sin(day + i)))
      lines.push([iso(date), s.market, s.crop, s.variety, min, max, modal, arrival].join(','))
    }
  })
  return `${lines.join('\n')}\n`
}

export function downloadText(fileName: string, text: string) {
  const url = URL.createObjectURL(new Blob([text], { type: 'text/csv;charset=utf-8' }))
  const a = document.createElement('a')
  a.href = url
  a.download = fileName
  a.click()
  URL.revokeObjectURL(url)
}
