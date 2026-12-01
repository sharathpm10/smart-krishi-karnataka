import { useState, type FormEvent, type ReactNode } from 'react'
import { Link } from 'react-router'
import { useTranslation } from 'react-i18next'
import { api, ApiError, type Offer, type OfferTerms } from '../../lib/api'
import { formatDateTime, formatQuantity, formatRupees } from '../../lib/format'
import { Alert, Button, Field, TextInput, useErrorMessage } from '../../components/ui'

/** Pieces shared by the listings, marketplace, orders and transport pages. */

export const smallButton = 'min-h-9 px-3 py-1 text-sm'

export function useCropName() {
  const { i18n } = useTranslation()
  return (en: string, kn: string) => (i18n.language === 'kn' ? kn : en)
}

const PILL: Record<string, string> = {
  OPEN: 'bg-sky-100 text-sky-900',
  ACCEPTED: 'bg-green-100 text-green-800',
  CONFIRMED: 'bg-green-100 text-green-800',
  PICKED_UP: 'bg-amber-100 text-amber-900',
  DELIVERED: 'bg-green-700 text-white',
  SOLD: 'bg-green-700 text-white',
  REJECTED: 'bg-red-100 text-red-800',
  CANCELLED: 'bg-red-100 text-red-800',
  WITHDRAWN: 'bg-stone-200 text-stone-700',
  CLOSED: 'bg-stone-200 text-stone-700',
}

export function StatusPill({ status }: { status: string }) {
  const { t } = useTranslation()
  return (
    <span className={`inline-block rounded-full px-3 py-0.5 text-xs font-semibold ${PILL[status] ?? 'bg-stone-100'}`}>
      {t(`trade.status.${status}`)}
    </span>
  )
}

export type Notice = { kind: 'success' | 'error' | 'info'; text: string } | null

export function NoticeBox({ notice }: { notice: Notice }) {
  return notice ? <Alert kind={notice.kind}>{notice.text}</Alert> : null
}

/** "₹2,200 × 30 q = ₹66,000" */
export function Terms({ price, qty, total }: { price: number; qty: number; total?: number }) {
  const { t } = useTranslation()
  return (
    <span className="tabular-nums">
      {formatRupees(price)}/{t('trade.q')} × {formatQuantity(qty)} {t('trade.q')} ={' '}
      <strong>{formatRupees(total ?? price * qty)}</strong>
    </span>
  )
}

/** Price + quantity (+ message) form used to make, counter and answer offers. */
export function TermsForm({
  idPrefix,
  initialPrice,
  initialQty,
  maxQty,
  submitLabel,
  onSubmit,
  onCancel,
}: {
  idPrefix: string
  initialPrice?: number | null
  initialQty?: number
  maxQty: number
  submitLabel: string
  onSubmit: (terms: OfferTerms) => Promise<void>
  onCancel?: () => void
}) {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const [price, setPrice] = useState(initialPrice ? String(initialPrice) : '')
  const [qty, setQty] = useState(initialQty ? String(initialQty) : '')
  const [message, setMessage] = useState('')
  const [errors, setErrors] = useState<{ price?: string; qty?: string; form?: string }>({})
  const [busy, setBusy] = useState(false)

  const p = Number(price.replace(',', '.'))
  const q = Number(qty.replace(',', '.'))
  const valid = price.trim() !== '' && qty.trim() !== '' && p > 0 && q > 0

  async function submit(e: FormEvent) {
    e.preventDefault()
    const next: typeof errors = {}
    if (!(p > 0)) next.price = t('errors.NUMBER_REQUIRED')
    if (!(q > 0)) next.qty = t('errors.NUMBER_REQUIRED')
    else if (q > maxQty) next.qty = t('errors.QUANTITY_TOO_HIGH')
    setErrors(next)
    if (Object.keys(next).length) return
    setBusy(true)
    try {
      await onSubmit({ pricePerQuintal: p, quantityQuintal: q, message: message.trim() || undefined })
    } catch (ex) {
      if (ex instanceof ApiError && ex.fieldErrors.length) {
        const f = Object.fromEntries(ex.fieldErrors.map((x) => [x.field, t(`errors.${x.code}`)]))
        setErrors({ price: f.pricePerQuintal, qty: f.quantityQuintal, form: t('errors.VALIDATION_FAILED') })
      } else {
        setErrors({ form: errorMessage(ex) })
      }
    } finally {
      setBusy(false)
    }
  }

  return (
    <form onSubmit={submit} noValidate className="space-y-3 rounded-xl border border-stone-200 bg-stone-50 p-4">
      <div className="grid gap-3 sm:grid-cols-2">
        <Field id={`${idPrefix}-price`} label={t('trade.pricePerQuintal')} error={errors.price}>
          <TextInput id={`${idPrefix}-price`} inputMode="decimal" value={price} invalid={!!errors.price} onChange={(e) => setPrice(e.target.value)} />
        </Field>
        <Field id={`${idPrefix}-qty`} label={t('trade.quantity')} hint={t('trade.maxQty', { qty: formatQuantity(maxQty) })} error={errors.qty}>
          <TextInput id={`${idPrefix}-qty`} inputMode="decimal" value={qty} invalid={!!errors.qty} onChange={(e) => setQty(e.target.value)} />
        </Field>
      </div>
      <Field id={`${idPrefix}-msg`} label={t('trade.message')} optional>
        <TextInput id={`${idPrefix}-msg`} maxLength={300} value={message} onChange={(e) => setMessage(e.target.value)} />
      </Field>
      {valid && (
        <p className="text-sm text-stone-700">
          {t('trade.total')}: <Terms price={p} qty={q} />
        </p>
      )}
      {errors.form && <Alert kind="error">{errors.form}</Alert>}
      <div className="flex flex-wrap gap-2">
        <Button type="submit" disabled={busy}>{submitLabel}</Button>
        {onCancel && <Button type="button" variant="secondary" onClick={onCancel}>{t('common.cancel')}</Button>}
      </div>
    </form>
  )
}

/** One negotiation, seen by the farmer or the buyer, with its history and the allowed moves. */
export function OfferCard({ offer, viewer, onChanged }: { offer: Offer; viewer: 'FARMER' | 'BUYER'; onChanged: (n: Notice) => void }) {
  const { t, i18n } = useTranslation()
  const name = useCropName()
  const errorMessage = useErrorMessage()
  const [countering, setCountering] = useState(false)
  const [busy, setBusy] = useState(false)
  const open = offer.status === 'OPEN'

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

  const who = (actor: string) =>
    actor === 'SYSTEM' ? t('trade.system') : actor === viewer ? t('trade.you') : viewer === 'FARMER' ? offer.buyerName : offer.farmerName

  return (
    <article className={`rounded-2xl border bg-white p-4 shadow-sm ${open && offer.myTurn ? 'border-amber-300' : 'border-stone-200'}`}>
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div>
          <p className="font-semibold">
            {name(offer.cropNameEn, offer.cropNameKn)}
            {offer.variety ? ` · ${offer.variety}` : ''} · {t('trade.grade')} {t(`trade.grades.${offer.qualityGrade}`)}
          </p>
          <p className="text-sm text-stone-600">
            {viewer === 'FARMER'
              ? `${offer.buyerName}${offer.buyerBusiness ? ` (${offer.buyerBusiness})` : ''}`
              : `${offer.farmerName} · ${offer.village}, ${i18n.language === 'kn' ? offer.districtNameKn : offer.districtNameEn}`}
          </p>
        </div>
        <StatusPill status={offer.status} />
      </div>

      <p className="mt-2 text-lg">
        <Terms price={offer.pricePerQuintal} qty={offer.quantityQuintal} total={offer.totalAmount} />
      </p>
      {offer.askingPrice !== null && (
        <p className="text-sm text-stone-500">{t('trade.askingWas', { price: formatRupees(offer.askingPrice) })}</p>
      )}

      {open && (
        <p className={`mt-2 text-sm font-semibold ${offer.myTurn ? 'text-amber-800' : 'text-stone-500'}`}>
          {offer.myTurn ? t('trade.yourTurn') : t('trade.waiting')}
        </p>
      )}

      <details className="mt-2">
        <summary className="cursor-pointer text-sm font-semibold text-green-800">{t('trade.history', { n: offer.events.length })}</summary>
        <ol className="mt-2 space-y-1 border-l-2 border-stone-200 pl-3 text-sm">
          {offer.events.map((e, i) => (
            <li key={i}>
              <span className="text-stone-500">{formatDateTime(e.createdAt, i18n.language)}</span> · <strong>{who(e.actor)}</strong>{' '}
              {t(`trade.actions.${e.action}`)}
              {e.pricePerQuintal !== null && e.quantityQuintal !== null && (
                <>: <Terms price={e.pricePerQuintal} qty={e.quantityQuintal} /></>
              )}
              {e.message && <span className="block text-stone-600">“{e.message}”</span>}
            </li>
          ))}
        </ol>
      </details>

      {open && (
        <div className="mt-3 space-y-3">
          {!countering && (
            <div className="flex flex-wrap gap-2">
              {offer.myTurn && (
                <>
                  <Button className={smallButton} disabled={busy} onClick={() => run(() => api.acceptOffer(offer.id), t('trade.acceptedNotice'))}>
                    {t('trade.accept')}
                  </Button>
                  <Button variant="secondary" className={smallButton} disabled={busy} onClick={() => setCountering(true)}>
                    {t('trade.counter')}
                  </Button>
                  <Button variant="secondary" className={smallButton} disabled={busy} onClick={() => run(() => api.rejectOffer(offer.id), t('trade.rejectedNotice'))}>
                    {t('trade.reject')}
                  </Button>
                </>
              )}
              {viewer === 'BUYER' && (
                <Button variant="ghost" className={smallButton} disabled={busy} onClick={() => run(() => api.withdrawOffer(offer.id), t('trade.withdrawnNotice'))}>
                  {t('trade.withdrawOffer')}
                </Button>
              )}
            </div>
          )}
          {countering && (
            <TermsForm
              idPrefix={`counter-${offer.id}`}
              initialPrice={offer.pricePerQuintal}
              initialQty={offer.quantityQuintal}
              maxQty={offer.listingRemaining}
              submitLabel={t('trade.sendCounter')}
              onCancel={() => setCountering(false)}
              onSubmit={async (terms) => {
                await api.counterOffer(offer.id, terms)
                setCountering(false)
                onChanged({ kind: 'success', text: t('trade.counterSent') })
              }}
            />
          )}
        </div>
      )}
      {offer.orderId !== null && (
        <Link to="/orders" className="mt-3 inline-block font-semibold text-green-800 underline">
          {t('trade.seeOrder', { id: offer.orderId })}
        </Link>
      )}
    </article>
  )
}

export function Section({ title, children, aside }: { title: string; children: ReactNode; aside?: ReactNode }) {
  return (
    <section className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-xl font-semibold">{title}</h2>
        {aside}
      </div>
      {children}
    </section>
  )
}

export function Empty({ children }: { children: ReactNode }) {
  return <p className="rounded-2xl border border-dashed border-stone-300 bg-white p-6 text-center text-stone-500">{children}</p>
}
