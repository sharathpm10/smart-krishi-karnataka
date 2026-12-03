import { useCallback } from 'react'
import type { TFunction } from 'i18next'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, type WeatherDay, type WeatherForecast } from '../lib/api'
import { useApi } from '../lib/useApi'
import { formatDate, formatDateTime, localeOf } from '../lib/format'

/** WMO weather codes (used by Open-Meteo) grouped into a few words farmers know. */
export function weatherKind(code: number | null): string {
  if (code === null) return 'unknown'
  if (code === 0) return 'clear'
  if (code === 1 || code === 2) return 'partly'
  if (code === 3) return 'cloudy'
  if (code === 45 || code === 48) return 'fog'
  if (code >= 51 && code <= 57) return 'drizzle'
  if (code === 61 || code === 63 || code === 66) return 'rain'
  if (code === 65 || code === 67) return 'heavyRain'
  if (code >= 80 && code <= 82) return 'showers'
  if (code >= 95) return 'thunder'
  return 'unknown'
}

const ICONS: Record<string, string> = {
  clear: '☀️', partly: '⛅', cloudy: '☁️', fog: '🌫️', drizzle: '🌦️', rain: '🌧️',
  heavyRain: '🌧️', showers: '🌦️', thunder: '⛈️', unknown: '❔',
}

export function weatherIcon(code: number | null): string {
  return ICONS[weatherKind(code)]
}

/** Today's date as "YYYY-MM-DD" in India time (forecasts use Asia/Kolkata days). */
export function todayIso(): string {
  return new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' })
}

export function dayLabel(date: string, lang: string, t: TFunction): string {
  const today = todayIso()
  if (date === today) return t('weather.today')
  const [y, m, d] = date.split('-').map(Number)
  const tomorrow = new Date(Date.UTC(y, m - 1, d - 1)).toISOString().slice(0, 10) === today
  if (tomorrow) return t('weather.tomorrow')
  return new Date(y, m - 1, d).toLocaleDateString(localeOf(lang), { weekday: 'short' })
}

const r0 = (v: number | null) => (v === null ? '–' : Math.round(v).toString())
const r1 = (v: number | null) => (v === null ? '–' : (Math.round(v * 10) / 10).toString())

/** One small tile per day: icon, temperatures, rain. */
export function WeatherDays({ days }: { days: WeatherDay[] }) {
  const { t, i18n } = useTranslation()
  return (
    <ul className="grid grid-cols-3 gap-2 sm:grid-cols-4 lg:grid-cols-7">
      {days.map((d) => (
        <li
          key={d.date}
          className={`rounded-xl border p-3 text-center ${d.heavyRain ? 'border-red-300 bg-red-50' : d.rain ? 'border-sky-300 bg-sky-50' : 'border-stone-200 bg-white'}`}
        >
          <p className="text-sm font-semibold">{dayLabel(d.date, i18n.language, t)}</p>
          <p className="text-xs text-stone-500">{formatDate(d.date, i18n.language, false)}</p>
          <p className="my-1 text-3xl" aria-hidden="true">{weatherIcon(d.weatherCode)}</p>
          <p className="text-xs text-stone-700">{t(`weather.kind.${weatherKind(d.weatherCode)}`)}</p>
          <p className="mt-1 font-semibold tabular-nums">
            {r0(d.tempMax)}° <span className="font-normal text-stone-500">/ {r0(d.tempMin)}°</span>
          </p>
          <p className="text-sm tabular-nums text-sky-800">
            💧 {r1(d.rainMm)} mm{d.rainChance !== null ? ` · ${d.rainChance}%` : ''}
          </p>
          {d.heavyRain ? (
            <p className="mt-1 text-xs font-semibold text-red-700">{t('weather.heavyRainTag')}</p>
          ) : d.rain ? (
            <p className="mt-1 text-xs font-semibold text-sky-800">{t('weather.rainTag')}</p>
          ) : null}
        </li>
      ))}
    </ul>
  )
}

/** The first rainy day within `withinDays`, or null. */
export function rainWithin(f: WeatherForecast, withinDays: number): WeatherDay | null {
  return f.days.slice(0, withinDays).find((d) => d.rain) ?? null
}

/** One-line summary of the coming days for a place. */
export function rainSummary(f: WeatherForecast, t: TFunction, lang: string, withinDays = 3): string {
  const first = rainWithin(f, withinDays)
  if (!first) return t('weather.noRainSoon', { days: withinDays })
  const heavy = f.days.slice(0, withinDays).some((d) => d.heavyRain)
  return t(heavy ? 'weather.heavyRainOn' : 'weather.rainOn', {
    day: dayLabel(first.date, lang, t),
    date: formatDate(first.date, lang, false),
  })
}

/** "Forecast from Open-Meteo, updated 12:10" with the required attribution link. */
export function WeatherSource({ f }: { f: WeatherForecast }) {
  const { t, i18n } = useTranslation()
  return (
    <p className="text-xs text-stone-500">
      {t('weather.sourceLine', { time: formatDateTime(f.fetchedAt, i18n.language) })}{' '}
      <a href="https://open-meteo.com/" target="_blank" rel="noreferrer" className="underline">
        Weather data by Open-Meteo.com
      </a>{' '}
      (CC BY 4.0)
    </p>
  )
}

/** Compact card: next 3 days for the user's own district (dashboard). */
export function DistrictWeatherCard({ districtId }: { districtId: number }) {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const load = useCallback((s: AbortSignal) => api.weatherDistrict(districtId, s), [districtId])
  const { state } = useApi(load)
  return (
    <section className="rounded-2xl border border-stone-200 bg-white p-5 shadow-sm">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h2 className="text-lg font-semibold">🌦️ {t('weather.cardTitle')}</h2>
        <Link to="/weather" className="text-sm font-semibold text-green-800 underline">{t('weather.open7')}</Link>
      </div>
      {state.kind === 'loading' && <p className="mt-2 text-stone-500">{t('weather.loading')}</p>}
      {state.kind === 'error' && <p className="mt-2 text-stone-600">{t('weather.unavailable')}</p>}
      {state.kind === 'success' && (
        <>
          <p className="mt-1 text-sm text-stone-600">{kn ? state.data.placeKn : state.data.placeEn}</p>
          <p className="mt-2 font-semibold">{rainSummary(state.data, t, i18n.language)}</p>
          <div className="mt-3">
            <WeatherDays days={state.data.days.slice(0, 3)} />
          </div>
          <div className="mt-2">
            <WeatherSource f={state.data} />
          </div>
        </>
      )}
    </section>
  )
}

/** One line under the best market in net return: will it rain there in the next 3 days? */
export function MarketRainNote({ lat, lng, name }: { lat: number; lng: number; name: string }) {
  const { t, i18n } = useTranslation()
  const load = useCallback((s: AbortSignal) => api.weatherPoint(lat, lng, s), [lat, lng])
  const { state } = useApi(load)
  if (state.kind === 'loading') return <p className="mt-2 text-sm text-stone-500">{t('weather.loading')}</p>
  if (state.kind === 'error') return <p className="mt-2 text-sm text-stone-500">{t('weather.unavailable')}</p>
  const soon = rainWithin(state.data, 3)
  return (
    <p className={`mt-2 rounded-lg px-3 py-2 text-sm ${soon ? (soon.heavyRain ? 'bg-red-100 text-red-900' : 'bg-sky-100 text-sky-900') : 'bg-white text-stone-700'}`}>
      {soon ? '🌧️' : '☀️'} {t('weather.atMarket', { market: name })} {rainSummary(state.data, t, i18n.language)}
      {soon ? ` ${t('weather.coverProduce')}` : ''}
    </p>
  )
}
