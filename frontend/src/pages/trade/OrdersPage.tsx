import { useCallback, useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { useAuth } from '../../auth/AuthContext'
import { api, ApiError, type Market, type Order, type VehiclePreset, type VehicleType } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { formatDateTime, formatQuantity, formatRupees } from '../../lib/format'
import { Alert, Button, Field, Select, TextInput, useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'
import { Empty, NoticeBox, StatusPill, Terms, smallButton, useCropName, type Notice } from './TradeParts'

/** Farmer and buyer: confirmed deals, the other side's contact, transport, cancel, delivery. */
export function OrdersPage() {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const [notice, setNotice] = useState<Notice>(null)

  const loadOrders = useCallback((s: AbortSignal) => api.myOrders(s), [])
  const orders = useApi(loadOrders)
  const loadRefs = useCallback(async (s: AbortSignal) => {
    const [defaults, markets] = await Promise.all([api.netReturnDefaults(s), api.markets(s)])
    return { vehicles: defaults.vehicles, markets }
  }, [])
  const refs = useApi(loadRefs)

  const refresh = (n: Notice) => {
    setNotice(n)
    orders.retry()
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold sm:text-3xl">{t('orders.title')}</h1>
        <p className="mt-1 text-stone-600">{t('orders.intro')}</p>
      </div>
      <Alert kind="info">{t('orders.noPayments')}</Alert>
      <NoticeBox notice={notice} />
      {orders.state.kind !== 'success' || refs.state.kind !== 'success' ? (
        <LoadingOrError
          kind={orders.state.kind === 'error' || refs.state.kind === 'error' ? 'error' : 'loading'}
          message={orders.state.kind === 'error' ? errorMessage(orders.state.error) : refs.state.kind === 'error' ? errorMessage(refs.state.error) : undefined}
          onRetry={() => { orders.retry(); refs.retry() }}
        />
      ) : orders.state.data.length === 0 ? (
        <Empty>{t('orders.none')}</Empty>
      ) : (
        <div className="space-y-4">
          {orders.state.data.map((o) => (
            <OrderCard key={o.id} order={o} vehicles={refs.state.kind === 'success' ? refs.state.data.vehicles : []} markets={refs.state.kind === 'success' ? refs.state.data.markets : []} onChanged={refresh} />
          ))}
        </div>
      )}
    </div>
  )
}

function OrderCard({ order, vehicles, markets, onChanged }: { order: Order; vehicles: VehiclePreset[]; markets: Market[]; onChanged: (n: Notice) => void }) {
  const { t, i18n } = useTranslation()
  const { user } = useAuth()
  const name = useCropName()
  const errorMessage = useErrorMessage()
  const [cancelling, setCancelling] = useState(false)
  const [reason, setReason] = useState('')
  const [busy, setBusy] = useState(false)
  const tr = order.transport
  const activeTransport = tr && tr.status !== 'CANCELLED' ? tr : null
  const pickedUp = activeTransport?.status === 'PICKED_UP' || activeTransport?.status === 'DELIVERED'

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
    <article className="rounded-2xl border border-stone-200 bg-white p-5 shadow-sm">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div>
          <p className="text-sm text-stone-500">{t('orders.number', { id: order.id })} · {formatDateTime(order.createdAt, i18n.language)}</p>
          <p className="text-lg font-semibold">
            {name(order.cropNameEn, order.cropNameKn)}{order.variety ? ` · ${order.variety}` : ''} · {t('trade.grade')} {t(`trade.grades.${order.qualityGrade}`)}
          </p>
          <p className="text-lg"><Terms price={order.pricePerQuintal} qty={order.quantityQuintal} total={order.totalAmount} /></p>
        </div>
        <StatusPill status={order.status} />
      </div>

      <div className="mt-4 grid gap-4 md:grid-cols-2">
        <div className="rounded-xl bg-stone-50 p-4">
          <p className="text-sm font-semibold text-stone-500">{t(`orders.contact${order.counterpartRole}`)}</p>
          <p className="font-semibold">{order.counterpartName}{order.counterpartBusiness ? ` (${order.counterpartBusiness})` : ''}</p>
          <a href={`tel:+91${order.counterpartPhone}`} className="text-lg font-semibold text-green-800 underline tabular-nums">{order.counterpartPhone}</a>
          <p className="mt-1 text-sm text-stone-600">{t('orders.pickupFrom')}: {order.village}, {i18n.language === 'kn' ? order.districtNameKn : order.districtNameEn}</p>
        </div>

        <div className="rounded-xl bg-stone-50 p-4">
          <p className="text-sm font-semibold text-stone-500">{t('orders.transport')}</p>
          {activeTransport ? (
            <div className="space-y-1">
              <div className="flex flex-wrap items-center gap-2">
                <span className="font-semibold">{t(`netReturn.vehicles.${activeTransport.vehicleType}`)} → {activeTransport.dropLabel}</span>
                <StatusPill status={activeTransport.status} />
              </div>
              <p className="text-sm tabular-nums">
                {t('orders.fareFormula', {
                  trips: activeTransport.trips,
                  km: formatQuantity(activeTransport.distanceKm),
                  rate: formatRupees(activeTransport.ratePerKm),
                })}{' '}
                = <strong>{formatRupees(activeTransport.fare)}</strong>
              </p>
              <p className="text-xs text-stone-500">{t(`trade.method.${activeTransport.distanceMethod}`)}</p>
              {activeTransport.transporterName ? (
                <p className="text-sm">
                  {t('orders.transporter')}: <strong>{activeTransport.transporterName}</strong> ·{' '}
                  <a href={`tel:+91${activeTransport.transporterPhone}`} className="font-semibold text-green-800 underline">{activeTransport.transporterPhone}</a>
                  {activeTransport.vehicleRegistration && <> · <span className="font-mono">{activeTransport.vehicleRegistration}</span></>}
                </p>
              ) : (
                <p className="text-sm text-stone-600">{t('orders.waitingTransporter')}</p>
              )}
              {order.status === 'CONFIRMED' && (activeTransport.status === 'OPEN' || activeTransport.status === 'ACCEPTED') && (
                <Button variant="secondary" className={smallButton} disabled={busy} onClick={() => run(() => api.cancelTransport(activeTransport.id), t('orders.transportCancelled'))}>
                  {t('orders.cancelTransport')}
                </Button>
              )}
            </div>
          ) : order.status === 'CONFIRMED' ? (
            <TransportForm order={order} vehicles={vehicles} markets={markets} onDone={onChanged} />
          ) : (
            <p className="text-sm text-stone-500">{t('orders.noTransport')}</p>
          )}
        </div>
      </div>

      {order.cancelReason && <p className="mt-3 text-sm text-red-800">{order.cancelReason}</p>}

      {order.status === 'CONFIRMED' && (
        <div className="mt-4 flex flex-wrap items-end gap-2">
          {user?.role === 'BUYER' && (
            <Button className={smallButton} disabled={busy} onClick={() => run(() => api.orderDelivered(order.id), t('orders.deliveredNotice'))}>
              {t('orders.markReceived')}
            </Button>
          )}
          {!pickedUp && !cancelling && (
            <Button variant="ghost" className={smallButton} onClick={() => setCancelling(true)}>{t('orders.cancel')}</Button>
          )}
          {cancelling && (
            <div className="flex w-full flex-wrap items-end gap-2">
              <div className="min-w-60 flex-1">
                <Field id={`reason-${order.id}`} label={t('orders.reason')} optional>
                  <TextInput id={`reason-${order.id}`} maxLength={200} value={reason} onChange={(e) => setReason(e.target.value)} />
                </Field>
              </div>
              <Button variant="danger" className={smallButton} disabled={busy} onClick={() => run(() => api.cancelOrder(order.id, reason.trim() || undefined), t('orders.cancelledNotice'))}>
                {t('orders.confirmCancel')}
              </Button>
              <Button variant="secondary" className={smallButton} onClick={() => setCancelling(false)}>{t('common.back')}</Button>
            </div>
          )}
        </div>
      )}
    </article>
  )
}

function TransportForm({ order, vehicles, markets, onDone }: { order: Order; vehicles: VehiclePreset[]; markets: Market[]; onDone: (n: Notice) => void }) {
  const { t, i18n } = useTranslation()
  const errorMessage = useErrorMessage()
  const [open, setOpen] = useState(false)
  const firstFit = vehicles.find((v) => v.capacityQuintal >= order.quantityQuintal) ?? vehicles[vehicles.length - 1]
  const [vehicleType, setVehicleType] = useState<VehicleType>(firstFit?.code ?? 'PICKUP')
  const [rate, setRate] = useState(String(firstFit?.ratePerKm ?? ''))
  const [marketId, setMarketId] = useState(String(markets[0]?.id ?? ''))
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  if (!open) return <Button className={smallButton} onClick={() => setOpen(true)}>{t('orders.requestTransport')}</Button>

  const preset = vehicles.find((v) => v.code === vehicleType)
  const trips = preset ? Math.ceil(order.quantityQuintal / preset.capacityQuintal) : 1

  async function submit(e: FormEvent) {
    e.preventDefault()
    const r = Number(rate.replace(',', '.'))
    if (!(r > 0)) {
      setError(t('errors.NUMBER_REQUIRED'))
      return
    }
    setBusy(true)
    setError(null)
    try {
      await api.requestTransport(order.id, { vehicleType, ratePerKm: r, dropMarketId: Number(marketId) })
      onDone({ kind: 'success', text: t('orders.transportRequested') })
    } catch (ex) {
      setError(ex instanceof ApiError && ex.fieldErrors.length ? t(`errors.${ex.fieldErrors[0].code}`) : errorMessage(ex))
    } finally {
      setBusy(false)
    }
  }

  return (
    <form onSubmit={submit} noValidate className="space-y-3">
      <Field id={`veh-${order.id}`} label={t('orders.vehicle')}>
        <Select
          id={`veh-${order.id}`}
          value={vehicleType}
          onChange={(e) => {
            const v = vehicles.find((x) => x.code === e.target.value)
            setVehicleType(e.target.value as VehicleType)
            if (v) setRate(String(v.ratePerKm))
          }}
        >
          {vehicles.map((v) => <option key={v.code} value={v.code}>{t(`netReturn.vehicles.${v.code}`)} ({t('orders.upTo', { q: v.capacityQuintal })})</option>)}
        </Select>
      </Field>
      <Field id={`rate-${order.id}`} label={t('orders.ratePerKm')} hint={t('orders.rateHint')} error={error ?? undefined}>
        <TextInput id={`rate-${order.id}`} inputMode="decimal" value={rate} invalid={!!error} onChange={(e) => setRate(e.target.value)} />
      </Field>
      <Field id={`drop-${order.id}`} label={t('orders.dropAt')}>
        <Select id={`drop-${order.id}`} value={marketId} onChange={(e) => setMarketId(e.target.value)}>
          {markets.map((m) => <option key={m.id} value={m.id}>{i18n.language === 'kn' ? m.nameKn : m.nameEn}</option>)}
        </Select>
      </Field>
      <p className="text-sm text-stone-700">{t('orders.formulaPreview', { trips, qty: formatQuantity(order.quantityQuintal), cap: preset?.capacityQuintal ?? '?' })}</p>
      <div className="flex flex-wrap gap-2">
        <Button type="submit" className={smallButton} disabled={busy}>{t('orders.sendRequest')}</Button>
        <Button type="button" variant="secondary" className={smallButton} onClick={() => setOpen(false)}>{t('common.cancel')}</Button>
      </div>
    </form>
  )
}
