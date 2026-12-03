import { useCallback, useEffect, useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, type District } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { useAuth } from '../../auth/AuthContext'
import { formatDate } from '../../lib/format'
import { Alert, Card, Field, Select, useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'
import { SpeakButton } from '../../components/SpeakButton'
import { WeatherDays, WeatherSource, dayLabel, rainSummary, rainWithin } from '../../components/Weather'

/** 7-day weather for a district (its headquarters town), with plain advice about rain. */
export function WeatherPage() {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const { user } = useAuth()
  const errorMessage = useErrorMessage()

  const loadDistricts = useCallback((s: AbortSignal) => api.districts(s), [])
  const districts = useApi(loadDistricts)
  const [districtId, setDistrictId] = useState<number | null>(user?.districtId ?? null)

  useEffect(() => {
    if (districtId === null && districts.state.kind === 'success') setDistrictId(districts.state.data[0]?.id ?? null)
  }, [districts.state, districtId])

  const loadWeather = useCallback(
    (s: AbortSignal) => (districtId === null ? new Promise<never>(() => {}) : api.weatherDistrict(districtId, s)),
    [districtId],
  )
  const weather = useApi(loadWeather)

  const sorted = useMemo<District[]>(() => {
    if (districts.state.kind !== 'success') return []
    return [...districts.state.data].sort((a, b) => (kn ? a.nameKn.localeCompare(b.nameKn, 'kn') : a.nameEn.localeCompare(b.nameEn)))
  }, [districts.state, kn])

  const f = weather.state.kind === 'success' ? weather.state.data : null
  const soon = f ? rainWithin(f, 3) : null
  const place = f ? (kn ? f.placeKn : f.placeEn) ?? '' : ''

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-3xl font-bold">{t('weather.title')}</h1>
        <p className="mt-1 text-stone-700">{t('weather.subtitle')}</p>
      </div>

      <Card>
        <Field id="weather-district" label={t('weather.district')}>
          <Select id="weather-district" value={districtId ?? ''} onChange={(e) => setDistrictId(Number(e.target.value))}>
            {sorted.map((d) => (
              <option key={d.id} value={d.id}>
                {kn ? d.nameKn : d.nameEn}
                {d.centreTown && d.centreTown !== d.nameEn ? ` (${d.centreTown})` : ''}
              </option>
            ))}
          </Select>
        </Field>
      </Card>

      {weather.state.kind !== 'success' ? (
        <LoadingOrError
          kind={weather.state.kind}
          message={weather.state.kind === 'error' ? errorMessage(weather.state.error) : undefined}
          onRetry={weather.retry}
        />
      ) : (
        f && (
          <>
            <Card className={soon ? (soon.heavyRain ? 'border-red-300 bg-red-50' : 'border-sky-300 bg-sky-50') : 'border-green-300 bg-green-50'}>
              <p className="text-sm font-semibold uppercase tracking-wide text-stone-600">{place}</p>
              <p className="mt-1 text-xl font-semibold">{rainSummary(f, t, i18n.language)}</p>
              <p className="mt-2 text-stone-700">{soon ? t('weather.adviceRain') : t('weather.adviceDry')}</p>
              {f.rainDays > 0 && f.firstRainDay && (
                <p className="mt-1 text-sm text-stone-600">
                  {t('weather.rainDaysWeek', { n: f.rainDays, date: formatDate(f.firstRainDay, i18n.language, false) })}
                </p>
              )}
              <SpeakButton
                key={`${districtId}-${f.fetchedAt}`}
                className="mt-3"
                build={(tt, l) => {
                  const p = (l === 'kn' ? f.placeKn : f.placeEn) ?? ''
                  const parts = [tt('speak.weatherFor', { place: p }), rainSummary(f, tt, l)]
                  const today = f.days[0]
                  if (today?.tempMax != null && today.tempMin != null)
                    parts.push(tt('speak.weatherTemp', { day: dayLabel(today.date, l, tt), max: Math.round(today.tempMax), min: Math.round(today.tempMin) }))
                  parts.push(soon ? tt('weather.adviceRain') : tt('weather.adviceDry'))
                  parts.push(tt('speak.weatherEnd'))
                  return parts.join(' ')
                }}
              />
            </Card>

            <Card>
              <h2 className="mb-3 text-lg font-semibold">{t('weather.next7')}</h2>
              <WeatherDays days={f.days} />
              <div className="mt-4 space-y-1">
                <p className="text-sm text-stone-600">
                  {t('weather.rule', { mm: f.rainMmLimit, pct: f.rainChanceLimit, heavy: f.heavyRainMmLimit })}
                </p>
                <WeatherSource f={f} />
              </div>
            </Card>

            <Alert kind="info">{t('weather.disclaimer')}</Alert>
          </>
        )
      )}
    </div>
  )
}
