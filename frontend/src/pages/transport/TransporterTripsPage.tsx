import { useCallback, useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { useAuth } from '../../auth/AuthContext'
import { api, ApiError, type TransportJob, type Vehicle, type VehicleType } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { formatDateTime, formatQuantity, formatRupees } from '../../lib/format'
import { Alert, Button, Card, Field, Select, TextInput, useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'
import { Empty, NoticeBox, Section, StatusPill, smallButton, useCropName, type Notice } from '../trade/TradeParts'

const TYPES: VehicleType[] = ['PICKUP', 'MINI_TRUCK', 'TRUCK']
const DEFAULT_CAPACITY: Record<VehicleType, string> = { PICKUP: '15', MINI_TRUCK: '40', TRUCK: '90' }

/** Transporter: my vehicles, open trip requests, and my accepted trips. */
export function TransporterTripsPage() {
  const { t } = useTranslation()
  const { user } = useAuth()
  const errorMessage = useErrorMessage()
  const [notice, setNotice] = useState<Notice>(null)
  const pending = user?.status !== 'ACTIVE'

  const loadVehicles = useCallback((s: AbortSignal) => api.myVehicles(s), [])
  const vehicles = useApi(loadVehicles)
  const loadOpen = useCallback((s: AbortSignal) => (pending ? Promise.resolve([] as TransportJob[]) : api.openTransportRequests(s)), [pending])
  const open = useApi(loadOpen)
  const loadJobs = useCallback((s: AbortSignal) => api.myTransportJobs(s), [])
  const jobs = useApi(loadJobs)

  const refresh = (n: Notice) => {
    setNotice(n)
    vehicles.retry()
    open.retry()
    jobs.retry()
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }
  const myVehicles = vehicles.state.kind === 'success' ? vehicles.state.data.filter((v) => v.active) : []

  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-2xl font-semibold sm:text-3xl">{t('trips.title')}</h1>
        <p className="mt-1 text-stone-600">{t('trips.intro')}</p>
      </div>
      {pending && <Alert kind="warning">{t('trips.pending')}</Alert>}
      <NoticeBox notice={notice} />

      <Section title={t('trips.myJobs')}>
        {jobs.state.kind !== 'success' ? (
          <LoadingOrError kind={jobs.state.kind} message={jobs.state.kind === 'error' ? errorMessage(jobs.state.error) : undefined} onRetry={jobs.retry} />
        ) : jobs.state.data.length === 0 ? (
          <Empty>{t('trips.noJobs')}</Empty>
        ) : (
          <div className="grid gap-4 lg:grid-cols-2">
            {jobs.state.data.map((j) => <TripCard key={j.id} job={j} mine onChanged={refresh} vehicles={[]} />)}
          </div>
        )}
      </Section>

      <Section title={t('trips.openTitle')} aside={<Button variant="secondary" className={smallButton} onClick={open.retry}>{t('common.refresh')}</Button>}>
        {pending ? null : open.state.kind !== 'success' ? (
          <LoadingOrError kind={open.state.kind} message={open.state.kind === 'error' ? errorMessage(open.state.error) : undefined} onRetry={open.retry} />
        ) : open.state.data.length === 0 ? (
          <Empty>{t('trips.noOpen')}</Empty>
        ) : (
          <div className="grid gap-4 lg:grid-cols-2">
            {open.state.data.map((j) => <TripCard key={j.id} job={j} vehicles={myVehicles} onChanged={refresh} />)}
          </div>
        )}
      </Section>

      <Section title={t('trips.vehiclesTitle')}>
        <Card>
          {vehicles.state.kind === 'success' && vehicles.state.data.length > 0 && (
            <ul className="mb-4 divide-y divide-stone-100">
              {vehicles.state.data.map((v) => (
                <li key={v.id} className="flex flex-wrap justify-between gap-2 py-2">
                  <span className="font-mono font-semibold">{v.registrationNumber}</span>
                  <span>{t(`netReturn.vehicles.${v.vehicleType}`)} · {formatQuantity(v.capacityQuintal)} {t('trade.q')}</span>
                </li>
              ))}
            </ul>
          )}
          <VehicleForm onAdded={refresh} />
        </Card>
      </Section>
    </div>
  )
}

function VehicleForm({ onAdded }: { onAdded: (n: Notice) => void }) {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const [type, setType] = useState<VehicleType>('MINI_TRUCK')
  const [reg, setReg] = useState('')
  const [capacity, setCapacity] = useState(DEFAULT_CAPACITY.MINI_TRUCK)
  const [error, setError] = useState<{ reg?: string; capacity?: string; form?: string }>({})
  const [busy, setBusy] = useState(false)

  async function submit(e: FormEvent) {
    e.preventDefault()
    const cap = Number(capacity.replace(',', '.'))
    if (!reg.trim()) return setError({ reg: t('errors.REQUIRED') })
    if (!(cap > 0)) return setError({ capacity: t('errors.NUMBER_REQUIRED') })
    setBusy(true)
    setError({})
    try {
      await api.addVehicle({ vehicleType: type, registrationNumber: reg, capacityQuintal: cap })
      setReg('')
      onAdded({ kind: 'success', text: t('trips.vehicleAdded') })
    } catch (ex) {
      if (ex instanceof ApiError && ex.code === 'INVALID_REGISTRATION') setError({ reg: errorMessage(ex) })
      else if (ex instanceof ApiError && ex.fieldErrors.length) setError({ capacity: t(`errors.${ex.fieldErrors[0].code}`) })
      else setError({ form: errorMessage(ex) })
    } finally {
      setBusy(false)
    }
  }

  return (
    <form onSubmit={submit} noValidate className="space-y-3">
      <h3 className="font-semibold">{t('trips.addVehicle')}</h3>
      <div className="grid gap-3 sm:grid-cols-3">
        <Field id="vtype" label={t('orders.vehicle')}>
          <Select id="vtype" value={type} onChange={(e) => { const v = e.target.value as VehicleType; setType(v); setCapacity(DEFAULT_CAPACITY[v]) }}>
            {TYPES.map((v) => <option key={v} value={v}>{t(`netReturn.vehicles.${v}`)}</option>)}
          </Select>
        </Field>
        <Field id="vreg" label={t('trips.registration')} hint={t('trips.registrationHint')} error={error.reg}>
          <TextInput id="vreg" maxLength={20} value={reg} invalid={!!error.reg} onChange={(e) => setReg(e.target.value)} />
        </Field>
        <Field id="vcap" label={t('trips.capacity')} error={error.capacity}>
          <TextInput id="vcap" inputMode="decimal" value={capacity} invalid={!!error.capacity} onChange={(e) => setCapacity(e.target.value)} />
        </Field>
      </div>
      {error.form && <Alert kind="error">{error.form}</Alert>}
      <Button type="submit" className={smallButton} disabled={busy}>{t('trips.addVehicle')}</Button>
    </form>
  )
}

function TripCard({ job, mine = false, vehicles, onChanged }: { job: TransportJob; mine?: boolean; vehicles: Vehicle[]; onChanged: (n: Notice) => void }) {
  const { t, i18n } = useTranslation()
  const name = useCropName()
  const errorMessage = useErrorMessage()
  const [vehicleId, setVehicleId] = useState(String(vehicles.find((v) => v.capacityQuintal * job.trips >= job.quantityQuintal)?.id ?? vehicles[0]?.id ?? ''))
  const [busy, setBusy] = useState(false)

  async function run(action: () => Promise<unknown>, success: string) {
    setBusy(true)
    try {
      await action()
      onChanged({ kind: 'success', text: success })
    } catch (e) {
      onChanged({ kind: 'error', text: errorMessage(e) })
    } finally {
      setBusy(false)
    }
  }

  return (
    <article className="rounded-2xl border border-stone-200 bg-white p-4 shadow-sm">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div>
          <p className="text-sm text-stone-500">{t('trips.number', { id: job.id })} · {formatDateTime(job.createdAt, i18n.language)}</p>
          <p className="font-semibold">{name(job.cropNameEn, job.cropNameKn)} · {formatQuantity(job.quantityQuintal)} {t('trade.q')}</p>
        </div>
        <StatusPill status={job.status} />
      </div>
      <p className="mt-2">
        <span className="font-semibold">{job.pickupLabel}</span> → <span className="font-semibold">{job.dropLabel}</span>
      </p>
      <p className="text-sm tabular-nums">
        {t(`netReturn.vehicles.${job.vehicleType}`)} ·{' '}
        {t('orders.fareFormula', { trips: job.trips, km: formatQuantity(job.distanceKm), rate: formatRupees(job.ratePerKm) })} ={' '}
        <strong className="text-lg">{formatRupees(job.fare)}</strong>
      </p>
      <p className="text-xs text-stone-500">{t(`trade.method.${job.distanceMethod}`)} · {t('trips.fareNote')}</p>

      {mine && (
        <div className="mt-3 space-y-1 rounded-xl bg-stone-50 p-3 text-sm">
          <p>{t('orders.contactFARMER')}: <strong>{job.farmerName}</strong> · <a className="font-semibold text-green-800 underline" href={`tel:+91${job.farmerPhone}`}>{job.farmerPhone}</a></p>
          <p>{t('orders.contactBUYER')}: <strong>{job.buyerName}</strong> · <a className="font-semibold text-green-800 underline" href={`tel:+91${job.buyerPhone}`}>{job.buyerPhone}</a></p>
          {job.vehicleRegistration && <p>{t('trips.registration')}: <span className="font-mono">{job.vehicleRegistration}</span></p>}
          {job.directionsUrl && (
            <a href={job.directionsUrl} target="_blank" rel="noopener noreferrer" className="inline-block font-semibold text-green-800 underline">{t('trips.directions')}</a>
          )}
        </div>
      )}

      <div className="mt-3 flex flex-wrap items-end gap-2">
        {!mine && job.status === 'OPEN' && (
          vehicles.length === 0 ? (
            <p className="text-sm text-amber-800">{t('trips.addVehicleFirst')}</p>
          ) : (
            <>
              <div className="min-w-48">
                <Field id={`pick-${job.id}`} label={t('trips.withVehicle')}>
                  <Select id={`pick-${job.id}`} value={vehicleId} onChange={(e) => setVehicleId(e.target.value)}>
                    {vehicles.map((v) => <option key={v.id} value={v.id}>{v.registrationNumber} ({formatQuantity(v.capacityQuintal)} {t('trade.q')})</option>)}
                  </Select>
                </Field>
              </div>
              <Button className={smallButton} disabled={busy} onClick={() => run(() => api.acceptTransport(job.id, Number(vehicleId)), t('trips.acceptedNotice'))}>
                {t('trips.accept')}
              </Button>
            </>
          )
        )}
        {mine && job.status === 'ACCEPTED' && (
          <Button className={smallButton} disabled={busy} onClick={() => run(() => api.jobPickedUp(job.id), t('trips.pickedUpNotice'))}>{t('trips.markPickedUp')}</Button>
        )}
        {mine && job.status === 'PICKED_UP' && (
          <Button className={smallButton} disabled={busy} onClick={() => run(() => api.jobDelivered(job.id), t('trips.deliveredNotice'))}>{t('trips.markDelivered')}</Button>
        )}
      </div>
    </article>
  )
}
