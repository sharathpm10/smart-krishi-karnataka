/**
 * Helpers for the admin price upload: the empty template and a DEMO sample file.
 * The DEMO file is generated in the browser with made-up prices for the last 14 days,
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

function isoDaysAgo(n: number): string {
  const d = new Date()
  d.setDate(d.getDate() - n)
  const pad = (x: number) => String(x).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

export function demoCsv(days = 14): string {
  const lines = [CSV_HEADER]
  DEMO_SERIES.forEach((s, i) => {
    for (let n = days - 1; n >= 0; n--) {
      // A smooth made-up wave, different for every market, so the chart has something to show.
      const wave = Math.sin((days - n) / 3 + i) * 0.08 + Math.cos((days - n) / 5 + i * 2) * 0.04
      const modal = round10(s.base * (1 + wave))
      const min = round10(modal * 0.85)
      const max = round10(modal * 1.12)
      const arrival = Math.round(80 + 40 * (1 + Math.sin(n + i)))
      lines.push([isoDaysAgo(n), s.market, s.crop, s.variety, min, max, modal, arrival].join(','))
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
