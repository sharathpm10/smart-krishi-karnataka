import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { useAuth } from '../../auth/AuthContext'
import { api, ApiError, type EstimateRequest, type EstimateResponse, type VehiclePreset } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { Alert, Button, Card, Field, Select, TextInput, useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'
import { NetReturnResults } from './NetReturnResults'

type OriginMode = 'saved' | 'gps' | 'district' | 'custom'

/** Numbers are kept as text while typing, and checked when the form is sent. */
interface FormState {
  cropId: string
  quantity: string
  lat: string
  lng: string
  vehicle: VehiclePreset['code'] | 'CUSTOM'
  capacity: string
  rate: string
  loading: string
  marketFee: string
  commission: string
  other: string
  maxDistance: string
  maxAge: string
}

const FIELD_FOR: Record<string, keyof FormState> = {
  cropId: 'cropId',
  quantityQuintal: 'quantity',
  originLat: 'lat',
  originLng: 'lng',
  vehicleCapacityQuintal: 'capacity',
  transportRatePerKm: 'rate',
  loadingPerQuintal: 'loading',
  marketFeePercent: 'marketFee',
  commissionPercent: 'commission',
  otherCostsPerTrip: 'other',
  maxDistanceKm: 'maxDistance',
  maxPriceAgeDays: 'maxAge',
}

const round4 = (n: number) => String(Math.round(n * 10000) / 10000)

/** Compare markets by ESTIMATED net return: price minus transport, loading, fees and commission. */
export function NetReturnPage() {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const { user } = useAuth()
  const errorMessage = useErrorMessage()

  const load = useCallback(async (s: AbortSignal) => {
    const [defaults, crops, districts] = await Promise.all([api.netReturnDefaults(s), api.crops(s), api.districts(s)])
    return { defaults, crops, districts }
  }, [])
  const refs = useApi(load)

  const [form, setForm] = useState<FormState | null>(null)
  const [originMode, setOriginMode] = useState<OriginMode>('district')
  const [districtId, setDistrictId] = useState<string>('')
  const [fieldErrors, setFieldErrors] = useState<Partial<Record<keyof FormState, string>>>({})
  const [message, setMessage] = useState<{ kind: 'error' | 'success' | 'info'; text: string } | null>(null)
  const [busy, setBusy] = useState(false)
  const [result, setResult] = useState<EstimateResponse | null>(null)

  // Fill the form with the default assumptions once they arrive.
  useEffect(() => {
    if (refs.state.kind !== 'success' || form) return
    const { defaults: d, crops, districts } = refs.state.data
    const pickup = d.vehicles[0]
    const myDistrict = districts.find((x) => x.id === user?.districtId) ?? districts[0]
    const hasSaved = d.savedLat !== null && d.savedLng !== null
    setOriginMode(hasSaved ? 'saved' : 'district')
    setDistrictId(String(myDistrict?.id ?? ''))
    setForm({
      cropId: String((crops.find((c) => c.code === 'TOMATO') ?? crops[0])?.id ?? ''),
      quantity: '20',
      lat: hasSaved ? round4(d.savedLat!) : round4(myDistrict?.latitude ?? 12.97),
      lng: hasSaved ? round4(d.savedLng!) : round4(myDistrict?.longitude ?? 77.59),
      vehicle: pickup.code,
      capacity: String(pickup.capacityQuintal),
      rate: String(pickup.ratePerKm),
      loading: String(d.loadingPerQuintal),
      marketFee: String(d.marketFeePercent),
      commission: String(d.commissionPercent),
      other: String(d.otherCostsPerTrip),
      maxDistance: String(d.maxDistanceKm),
      maxAge: String(d.maxPriceAgeDays),
    })
  }, [refs.state, form, user?.districtId])

  const sortedCrops = useMemo(() => {
    if (refs.state.kind !== 'success') return []
    return [...refs.state.data.crops].sort((a, b) => (kn ? a.nameKn.localeCompare(b.nameKn, 'kn') : a.nameEn.localeCompare(b.nameEn)))
  }, [refs.state, kn])

  if (refs.state.kind !== 'success' || !form)
    return (
      <LoadingOrError
        kind={refs.state.kind === 'error' ? 'error' : 'loading'}
        message={refs.state.kind === 'error' ? errorMessage(refs.state.error) : undefined}
        onRetry={refs.retry}
      />
    )
  const { defaults, districts } = refs.state.data
  const set = (patch: Partial<FormState>) => setForm((f) => (f ? { ...f, ...patch } : f))

  function chooseDistrict(id: string) {
    setDistrictId(id)
    const d = districts.find((x) => String(x.id) === id)
    if (d?.latitude != null && d.longitude != null) set({ lat: round4(d.latitude), lng: round4(d.longitude) })
  }

  function chooseOrigin(mode: OriginMode) {
    setOriginMode(mode)
    setMessage(null)
    if (mode === 'saved' && defaults.savedLat !== null && defaults.savedLng !== null) {
      set({ lat: round4(defaults.savedLat), lng: round4(defaults.savedLng) })
    } else if (mode === 'district') {
      chooseDistrict(districtId)
    } else if (mode === 'gps') {
      if (!navigator.geolocation) {
        setMessage({ kind: 'error', text: t('netReturn.gpsUnavailable') })
        return
      }
      setMessage({ kind: 'info', text: t('netReturn.gpsWaiting') })
      navigator.geolocation.getCurrentPosition(
        (pos) => {
          set({ lat: round4(pos.coords.latitude), lng: round4(pos.coords.longitude) })
          setMessage({ kind: 'success', text: t('netReturn.gpsOk', { metres: Math.round(pos.coords.accuracy) }) })
        },
        () => setMessage({ kind: 'error', text: t('netReturn.gpsDenied') }),
        { enableHighAccuracy: true, timeout: 15000 },
      )
    }
  }

  function chooseVehicle(code: FormState['vehicle']) {
    const v = defaults.vehicles.find((x) => x.code === code)
    set(v ? { vehicle: code, capacity: String(v.capacityQuintal), rate: String(v.ratePerKm) } : { vehicle: code })
  }

  async function saveLocation() {
    if (!form) return
    setMessage(null)
    try {
      await api.saveFarmerLocation(Number(form.lat), Number(form.lng))
      setMessage({ kind: 'success', text: t('netReturn.locationSaved') })
    } catch (e) {
      setMessage({ kind: 'error', text: errorMessage(e) })
    }
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    if (!form) return
    setFieldErrors({})
    setMessage(null)
    const num = (v: string) => (v.trim() === '' ? NaN : Number(v.replace(',', '.')))
    const req: EstimateRequest = {
      cropId: Number(form.cropId),
      quantityQuintal: num(form.quantity),
      originLat: num(form.lat),
      originLng: num(form.lng),
      vehicleCapacityQuintal: num(form.capacity),
      transportRatePerKm: num(form.rate),
      loadingPerQuintal: num(form.loading),
      marketFeePercent: num(form.marketFee),
      commissionPercent: num(form.commission),
      otherCostsPerTrip: num(form.other),
      maxDistanceKm: Math.round(num(form.maxDistance)),
      maxPriceAgeDays: Math.round(num(form.maxAge)),
    }
    const bad = Object.entries(req).filter(([, v]) => Number.isNaN(v)).map(([k]) => FIELD_FOR[k])
    if (bad.length) {
      setFieldErrors(Object.fromEntries(bad.map((k) => [k, t('errors.NUMBER_REQUIRED')])))
      return
    }
    setBusy(true)
    try {
      setResult(await api.netReturnEstimate(req))
      setTimeout(() => document.getElementById('results')?.scrollIntoView({ behavior: 'smooth' }), 50)
    } catch (ex) {
      if (ex instanceof ApiError && ex.fieldErrors.length > 0) {
        setFieldErrors(Object.fromEntries(ex.fieldErrors.map((f) => [FIELD_FOR[f.field] ?? f.field, t(`errors.${f.code}`)])))
        setMessage({ kind: 'error', text: t('errors.VALIDATION_FAILED') })
      } else {
        setMessage({ kind: 'error', text: errorMessage(ex) })
      }
    } finally {
      setBusy(false)
    }
  }

  const numberInput = (key: keyof FormState, extra: { step?: string; suffix?: string } = {}) => (
    <div className="flex items-center gap-2">
      <TextInput
        id={key}
        inputMode="decimal"
        value={form[key]}
        invalid={!!fieldErrors[key]}
        onChange={(e) => set({ [key]: e.target.value } as Partial<FormState>)}
      />
      {extra.suffix && <span className="shrink-0 text-sm text-stone-600">{extra.suffix}</span>}
    </div>
  )

  const originButtons: { mode: OriginMode; label: string; show: boolean }[] = [
    { mode: 'saved', label: t('netReturn.originSaved'), show: defaults.savedLat !== null },
    { mode: 'gps', label: t('netReturn.originGps'), show: true },
    { mode: 'district', label: t('netReturn.originDistrict'), show: true },
    { mode: 'custom', label: t('netReturn.originCustom'), show: true },
  ]
  const selectedDistrict = districts.find((d) => String(d.id) === districtId)

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold sm:text-3xl">{t('netReturn.title')}</h1>
        <p className="mt-1 text-stone-600">{t('netReturn.intro')}</p>
      </div>

      <form onSubmit={submit} className="space-y-6" noValidate>
        <Card>
          <h2 className="mb-4 text-lg font-semibold">1. {t('netReturn.step1')}</h2>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="cropId" label={t('prices.crop')} error={fieldErrors.cropId}>
              <Select id="cropId" value={form.cropId} onChange={(e) => set({ cropId: e.target.value })}>
                {sortedCrops.map((c) => (
                  <option key={c.id} value={c.id}>{kn ? `${c.nameKn} (${c.nameEn})` : `${c.nameEn} (${c.nameKn})`}</option>
                ))}
              </Select>
            </Field>
            <Field id="quantity" label={t('netReturn.quantity')} hint={t('netReturn.quantityHint')} error={fieldErrors.quantity}>
              {numberInput('quantity', { suffix: t('netReturn.quintal') })}
            </Field>
          </div>
        </Card>

        <Card>
          <h2 className="mb-1 text-lg font-semibold">2. {t('netReturn.step2')}</h2>
          <p className="mb-4 text-sm text-stone-600">{t('netReturn.step2Hint')}</p>
          <div className="mb-4 flex flex-wrap gap-2" role="group" aria-label={t('netReturn.step2')}>
            {originButtons.filter((b) => b.show).map((b) => (
              <Button key={b.mode} type="button" variant={originMode === b.mode ? 'primary' : 'secondary'} onClick={() => chooseOrigin(b.mode)}>
                {b.label}
              </Button>
            ))}
          </div>
          {originMode === 'district' && (
            <div className="mb-4 max-w-md space-y-1">
              <Field id="district" label={t('prices.district')} hint={selectedDistrict?.centreTown ? t('netReturn.districtHint', { town: selectedDistrict.centreTown }) : undefined}>
                <Select id="district" value={districtId} onChange={(e) => chooseDistrict(e.target.value)}>
                  {districts.map((d) => <option key={d.id} value={d.id}>{kn ? d.nameKn : d.nameEn}</option>)}
                </Select>
              </Field>
            </div>
          )}
          {message && <div className="mb-4"><Alert kind={message.kind}>{message.text}</Alert></div>}
          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="lat" label={t('netReturn.latitude')} error={fieldErrors.lat}>
              <TextInput id="lat" inputMode="decimal" value={form.lat} invalid={!!fieldErrors.lat} readOnly={originMode !== 'custom'}
                onChange={(e) => set({ lat: e.target.value })} className={originMode !== 'custom' ? 'bg-stone-50' : undefined} />
            </Field>
            <Field id="lng" label={t('netReturn.longitude')} error={fieldErrors.lng}>
              <TextInput id="lng" inputMode="decimal" value={form.lng} invalid={!!fieldErrors.lng} readOnly={originMode !== 'custom'}
                onChange={(e) => set({ lng: e.target.value })} className={originMode !== 'custom' ? 'bg-stone-50' : undefined} />
            </Field>
          </div>
          {user?.role === 'FARMER' && (originMode === 'gps' || originMode === 'custom') && (
            <Button type="button" variant="ghost" className="mt-3" onClick={saveLocation}>{t('netReturn.saveLocation')}</Button>
          )}
        </Card>

        <Card>
          <h2 className="mb-1 text-lg font-semibold">3. {t('netReturn.step3')}</h2>
          <Alert kind="warning">{t('netReturn.assumptionsWarning')}</Alert>
          <div className="mt-4 mb-4 flex flex-wrap gap-2" role="group" aria-label={t('netReturn.vehicle')}>
            {defaults.vehicles.map((v) => (
              <Button key={v.code} type="button" variant={form.vehicle === v.code ? 'primary' : 'secondary'} onClick={() => chooseVehicle(v.code)}>
                {t(`netReturn.vehicles.${v.code}`)} · {v.capacityQuintal} {t('netReturn.quintal')}
              </Button>
            ))}
          </div>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            <Field id="capacity" label={t('netReturn.capacity')} error={fieldErrors.capacity}>
              {numberInput('capacity', { suffix: t('netReturn.quintal') })}
            </Field>
            <Field id="rate" label={t('netReturn.rate')} hint={t('netReturn.rateHint')} error={fieldErrors.rate}>
              {numberInput('rate', { suffix: '₹/km' })}
            </Field>
            <Field id="loading" label={t('netReturn.loading')} error={fieldErrors.loading}>
              {numberInput('loading', { suffix: `₹/${t('netReturn.quintal')}` })}
            </Field>
            <Field id="marketFee" label={t('netReturn.marketFee')} hint={t('netReturn.marketFeeHint')} error={fieldErrors.marketFee}>
              {numberInput('marketFee', { suffix: '%' })}
            </Field>
            <Field id="commission" label={t('netReturn.commission')} hint={t('netReturn.commissionHint')} error={fieldErrors.commission}>
              {numberInput('commission', { suffix: '%' })}
            </Field>
            <Field id="other" label={t('netReturn.other')} hint={t('netReturn.otherHint')} error={fieldErrors.other}>
              {numberInput('other', { suffix: `₹/${t('netReturn.trip')}` })}
            </Field>
            <Field id="maxDistance" label={t('netReturn.maxDistance')} error={fieldErrors.maxDistance}>
              {numberInput('maxDistance', { suffix: 'km' })}
            </Field>
            <Field id="maxAge" label={t('netReturn.maxAge')} hint={t('netReturn.maxAgeHint')} error={fieldErrors.maxAge}>
              {numberInput('maxAge', { suffix: t('netReturn.days') })}
            </Field>
          </div>
        </Card>

        <Button type="submit" disabled={busy} className="w-full sm:w-auto">
          {busy ? t('netReturn.calculating') : t('netReturn.calculate')}
        </Button>
      </form>

      {result && (
        <div id="results">
          <NetReturnResults result={result} />
        </div>
      )}
    </div>
  )
}
