/** Number and date formatting shared by the price pages. */

const rupee = new Intl.NumberFormat('en-IN', { maximumFractionDigits: 0 })

/** 125000 -> "₹1,25,000" (Indian digit grouping). */
export function formatRupees(value: number): string {
  return `₹${rupee.format(value)}`
}

export function formatNumber(value: number): string {
  return rupee.format(value)
}

export function localeOf(language: string): string {
  return language === 'kn' ? 'kn-IN' : 'en-IN'
}

/** "2026-12-01" -> "1 Dec 2026" (or Kannada). Dates from the API are plain calendar dates. */
export function formatDate(isoDate: string, language: string, withYear = true): string {
  const [y, m, d] = isoDate.split('-').map(Number)
  return new Date(y, m - 1, d).toLocaleDateString(localeOf(language), {
    day: 'numeric',
    month: 'short',
    ...(withYear ? { year: 'numeric' } : {}),
  })
}
