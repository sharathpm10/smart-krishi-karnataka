import { useCallback, useMemo, useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { api, ApiError, type PriceAlert } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { formatDate, formatRupees } from '../../lib/format'
import { Alert, Button, Card, Field, Select, TextInput, useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'

const MAX_ALERTS = 10

/** "Tell me when the ragi price at Mandya goes above ₹3,800." Checked whenever new prices are uploaded. */
export function AlertsPage() {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const errorMessage = useErrorMessage()
  const loadRefs = useCallback(async (s: AbortSignal) => {
    const [crops, markets] = await Promise.all([api.crops(s), api.markets(s)])
    return { crops, markets }
  }, [])
  const refs = useApi(loadRefs)
  const loadAlerts = useCallback((s: AbortSignal) => api.myAlerts(s), [])
  const alerts = useApi(loadAlerts)

  const [cropId, setCropId] = useState('')
  const [marketId, setMarketId] = useState('')
  const [direction, setDirection] = useState<'ABOVE' | 'BELOW'>('ABOVE')
  const [price, setPrice] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [saved, setSaved] = useState(false)
  const [busy, setBusy] = useState(false)

  const markets = useMemo(
    () => (refs.state.kind === 'success' ? [...refs.state.data.markets].sort((a, b) => a.nameEn.localeCompare(b.nameEn)) : []),
    [refs.state],
  )

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    setSaved(false)
    const value = Number(price)
    if (!cropId) return setError(t('alerts.chooseCrop'))
    if (!Number.isFinite(value) || value <= 0) return setError(t('alerts.enterPrice'))
    setBusy(true)
    try {
      await api.createAlert({ cropId: Number(cropId), marketId: marketId ? Number(marketId) : null, direction, thresholdPrice: value })
      setSaved(true)
      setPrice('')
      alerts.retry()
    } catch (err) {
      setError(err instanceof ApiError ? errorMessage(err) : String(err))
    } finally {
      setBusy(false)
    }
  }

  const remove = async (a: PriceAlert) => {
    await api.deleteAlert(a.id).catch(() => {})
    alerts.retry()
  }

  const count = alerts.state.kind === 'success' ? alerts.state.data.length : 0

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold sm:text-3xl">{t('alerts.title')}</h1>
        <p className="mt-1 text-stone-600">{t('alerts.intro')}</p>
      </div>

      <Card>
        <h2 className="text-lg font-semibold">{t('alerts.newTitle')}</h2>
        {refs.state.kind !== 'success' ? (
          <LoadingOrError kind={refs.state.kind} message={refs.state.kind === 'error' ? errorMessage(refs.state.error) : undefined} onRetry={refs.retry} />
        ) : (
          <form onSubmit={submit} className="mt-4 grid gap-4 sm:grid-cols-2 lg:grid-cols-4" noValidate>
            <Field id="alertCrop" label={t('prices.crop')}>
              <Select id="alertCrop" value={cropId} onChange={(e) => setCropId(e.target.value)}>
                <option value="">{t('alerts.chooseCrop')}</option>
                {refs.state.data.crops.map((c) => (
                  <option key={c.id} value={c.id}>{c.nameEn} ({c.nameKn})</option>
                ))}
              </Select>
            </Field>
            <Field id="alertMarket" label={t('prices.market')}>
              <Select id="alertMarket" value={marketId} onChange={(e) => setMarketId(e.target.value)}>
                <option value="">{t('alerts.anyMarket')}</option>
                {markets.map((m) => (
                  <option key={m.id} value={m.id}>{kn ? m.nameKn : m.nameEn}</option>
                ))}
              </Select>
            </Field>
            <Field id="alertDirection" label={t('alerts.when')}>
              <Select id="alertDirection" value={direction} onChange={(e) => setDirection(e.target.value as 'ABOVE' | 'BELOW')}>
                <option value="ABOVE">{t('alerts.goesAbove')}</option>
                <option value="BELOW">{t('alerts.goesBelow')}</option>
              </Select>
            </Field>
            <Field id="alertPrice" label={t('alerts.price')}>
              <TextInput id="alertPrice" inputMode="numeric" value={price} onChange={(e) => setPrice(e.target.value.replace(/[^\d.]/g, ''))} placeholder="3800" />
            </Field>
            <div className="sm:col-span-2 lg:col-span-4 flex flex-wrap items-center gap-3">
              <Button type="submit" disabled={busy || count >= MAX_ALERTS}>{t('alerts.save')}</Button>
              <span className="text-sm text-stone-500">{t('alerts.limit', { n: MAX_ALERTS })}</span>
            </div>
          </form>
        )}
        {error && <div className="mt-4"><Alert kind="error">{error}</Alert></div>}
        {saved && <div className="mt-4"><Alert kind="success">{t('alerts.saved')}</Alert></div>}
      </Card>

      <Card>
        <h2 className="text-lg font-semibold">{t('alerts.mine')}</h2>
        {alerts.state.kind !== 'success' ? (
          <LoadingOrError kind={alerts.state.kind} message={alerts.state.kind === 'error' ? errorMessage(alerts.state.error) : undefined} onRetry={alerts.retry} />
        ) : alerts.state.data.length === 0 ? (
          <p className="mt-2 text-stone-600">{t('alerts.none')}</p>
        ) : (
          <ul className="mt-3 divide-y divide-stone-100">
            {alerts.state.data.map((a) => (
              <li key={a.id} className="flex flex-wrap items-center justify-between gap-3 py-3">
                <div>
                  <p className="font-semibold">
                    {t('alerts.summary', {
                      crop: kn ? a.cropNameKn : a.cropNameEn,
                      market: a.marketId ? (kn ? a.marketNameKn : a.marketNameEn) : t('alerts.anyMarketShort'),
                      direction: a.direction === 'ABOVE' ? t('alerts.above') : t('alerts.below'),
                      price: formatRupees(a.thresholdPrice),
                    })}
                  </p>
                  <p className="text-sm text-stone-500">
                    {a.lastTriggeredOn ? t('alerts.lastFired', { date: formatDate(a.lastTriggeredOn, i18n.language) }) : t('alerts.notFired')}
                  </p>
                </div>
                <Button variant="ghost" onClick={() => remove(a)}>{t('alerts.delete')}</Button>
              </li>
            ))}
          </ul>
        )}
      </Card>

      <Card>
        <h2 className="font-semibold">{t('alerts.howTitle')}</h2>
        <ul className="mt-2 list-disc space-y-1 pl-5 text-sm text-stone-600">
          <li>{t('alerts.how1')}</li>
          <li>{t('alerts.how2')}</li>
          <li>{t('alerts.how3')}</li>
        </ul>
      </Card>
    </div>
  )
}
