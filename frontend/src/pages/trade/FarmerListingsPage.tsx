import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { useTranslation } from 'react-i18next'
import { api, ApiError, type QualityGrade } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { formatDate, formatQuantity, formatRupees } from '../../lib/format'
import { Button, Card, Field, Select, TextInput, useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'
import { Empty, NoticeBox, OfferCard, Section, StatusPill, smallButton, useCropName, type Notice } from './TradeParts'

const GRADES: QualityGrade[] = ['A', 'B', 'C', 'UNGRADED']
const today = () => new Date().toLocaleDateString('en-CA') // yyyy-mm-dd in local time

interface ListingForm {
  cropId: string
  variety: string
  qualityGrade: QualityGrade
  quantity: string
  askingPrice: string
  availableFrom: string
  village: string
  notes: string
}

/** Farmer: add crop listings, answer buyers' offers, withdraw listings. */
export function FarmerListingsPage() {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const name = useCropName()
  const errorMessage = useErrorMessage()
  const [notice, setNotice] = useState<Notice>(null)

  const loadRefs = useCallback(async (s: AbortSignal) => {
    const [crops, profile] = await Promise.all([api.crops(s), api.farmerProfile(s)])
    return { crops, profile }
  }, [])
  const refs = useApi(loadRefs)
  const loadListings = useCallback((s: AbortSignal) => api.myListings(s), [])
  const listings = useApi(loadListings)
  const loadOffers = useCallback((s: AbortSignal) => api.myOffers(s), [])
  const offers = useApi(loadOffers)

  const [form, setForm] = useState<ListingForm | null>(null)
  const [errors, setErrors] = useState<Partial<Record<keyof ListingForm, string>>>({})
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    if (refs.state.kind !== 'success' || form) return
    const { crops, profile } = refs.state.data
    setForm({
      cropId: String((crops.find((c) => c.code === 'TOMATO') ?? crops[0])?.id ?? ''),
      variety: '',
      qualityGrade: 'UNGRADED',
      quantity: '',
      askingPrice: '',
      availableFrom: today(),
      village: profile.village,
      notes: '',
    })
  }, [refs.state, form])

  const sortedCrops = useMemo(() => {
    if (refs.state.kind !== 'success') return []
    return [...refs.state.data.crops].sort((a, b) => (kn ? a.nameKn.localeCompare(b.nameKn, 'kn') : a.nameEn.localeCompare(b.nameEn)))
  }, [refs.state, kn])

  const refresh = (n: Notice) => {
    setNotice(n)
    listings.retry()
    offers.retry()
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    if (!form) return
    const qty = Number(form.quantity.replace(',', '.'))
    const ask = form.askingPrice.trim() === '' ? undefined : Number(form.askingPrice.replace(',', '.'))
    const next: typeof errors = {}
    if (!(qty > 0)) next.quantity = t('errors.NUMBER_REQUIRED')
    if (ask !== undefined && !(ask > 0)) next.askingPrice = t('errors.NUMBER_REQUIRED')
    if (!form.village.trim()) next.village = t('errors.REQUIRED')
    setErrors(next)
    if (Object.keys(next).length) return
    setBusy(true)
    setNotice(null)
    try {
      await api.createListing({
        cropId: Number(form.cropId),
        variety: form.variety.trim() || undefined,
        qualityGrade: form.qualityGrade,
        quantityQuintal: qty,
        askingPrice: ask,
        availableFrom: form.availableFrom,
        village: form.village.trim(),
        notes: form.notes.trim() || undefined,
      })
      setForm((f) => (f ? { ...f, variety: '', quantity: '', askingPrice: '', notes: '' } : f))
      refresh({ kind: 'success', text: t('listings.created') })
    } catch (ex) {
      if (ex instanceof ApiError && ex.fieldErrors.length) {
        const map: Record<string, keyof ListingForm> = { quantityQuintal: 'quantity' }
        setErrors(Object.fromEntries(ex.fieldErrors.map((f) => [map[f.field] ?? f.field, t(`errors.${f.code}`)])))
      } else {
        setNotice({ kind: 'error', text: errorMessage(ex) })
      }
    } finally {
      setBusy(false)
    }
  }

  async function withdraw(id: number) {
    try {
      await api.withdrawListing(id)
      refresh({ kind: 'success', text: t('listings.withdrawn') })
    } catch (e) {
      setNotice({ kind: 'error', text: errorMessage(e) })
    }
  }

  if (refs.state.kind !== 'success' || !form)
    return <LoadingOrError kind={refs.state.kind === 'error' ? 'error' : 'loading'} message={refs.state.kind === 'error' ? errorMessage(refs.state.error) : undefined} onRetry={refs.retry} />
  const set = (patch: Partial<ListingForm>) => setForm((f) => (f ? { ...f, ...patch } : f))
  const openOffers = offers.state.kind === 'success' ? offers.state.data.filter((o) => o.status === 'OPEN') : []
  const closedOffers = offers.state.kind === 'success' ? offers.state.data.filter((o) => o.status !== 'OPEN') : []

  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-2xl font-semibold sm:text-3xl">{t('listings.title')}</h1>
        <p className="mt-1 text-stone-600">{t('listings.intro')}</p>
      </div>
      <NoticeBox notice={notice} />

      <Section title={t('listings.offersTitle')}>
        {offers.state.kind !== 'success' ? (
          <LoadingOrError kind={offers.state.kind} message={offers.state.kind === 'error' ? errorMessage(offers.state.error) : undefined} onRetry={offers.retry} />
        ) : openOffers.length === 0 ? (
          <Empty>{t('listings.noOffers')}</Empty>
        ) : (
          <div className="grid gap-4 lg:grid-cols-2">
            {[...openOffers].sort((a, b) => Number(b.myTurn) - Number(a.myTurn)).map((o) => (
              <OfferCard key={o.id} offer={o} viewer="FARMER" onChanged={refresh} />
            ))}
          </div>
        )}
      </Section>

      <Card>
        <h2 className="mb-1 text-lg font-semibold">{t('listings.addTitle')}</h2>
        <p className="mb-4 text-sm text-stone-600">
          {t('listings.pickupHint')} <Link to="/net-return" className="font-semibold text-green-800 underline">{t('nav.netReturn')}</Link>
        </p>
        <p className="mb-4 text-sm text-stone-600">
          {t('listings.photoHint')} <Link to="/photo-check" className="font-semibold text-green-800 underline">{t('dashboard.farmer.photo')}</Link>
        </p>
        <form onSubmit={submit} noValidate className="space-y-4">
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            <Field id="cropId" label={t('prices.crop')}>
              <Select id="cropId" value={form.cropId} onChange={(e) => set({ cropId: e.target.value })}>
                {sortedCrops.map((c) => <option key={c.id} value={c.id}>{kn ? `${c.nameKn} (${c.nameEn})` : `${c.nameEn} (${c.nameKn})`}</option>)}
              </Select>
            </Field>
            <Field id="variety" label={t('listings.variety')} optional>
              <TextInput id="variety" maxLength={60} value={form.variety} onChange={(e) => set({ variety: e.target.value })} />
            </Field>
            <Field id="qualityGrade" label={t('trade.grade')} hint={t('listings.gradeHint')}>
              <Select id="qualityGrade" value={form.qualityGrade} onChange={(e) => set({ qualityGrade: e.target.value as QualityGrade })}>
                {GRADES.map((g) => <option key={g} value={g}>{t(`trade.grades.${g}`)}</option>)}
              </Select>
            </Field>
            <Field id="quantity" label={t('trade.quantity')} error={errors.quantity}>
              <TextInput id="quantity" inputMode="decimal" value={form.quantity} invalid={!!errors.quantity} onChange={(e) => set({ quantity: e.target.value })} />
            </Field>
            <Field id="askingPrice" label={t('listings.askingPrice')} hint={t('listings.askingHint')} optional error={errors.askingPrice}>
              <TextInput id="askingPrice" inputMode="decimal" value={form.askingPrice} invalid={!!errors.askingPrice} onChange={(e) => set({ askingPrice: e.target.value })} />
            </Field>
            <Field id="availableFrom" label={t('listings.availableFrom')} error={errors.availableFrom}>
              <TextInput id="availableFrom" type="date" value={form.availableFrom} onChange={(e) => set({ availableFrom: e.target.value })} />
            </Field>
            <Field id="village" label={t('dashboard.village')} error={errors.village}>
              <TextInput id="village" maxLength={100} value={form.village} invalid={!!errors.village} onChange={(e) => set({ village: e.target.value })} />
            </Field>
            <div className="sm:col-span-2">
              <Field id="notes" label={t('listings.notes')} optional>
                <TextInput id="notes" maxLength={500} value={form.notes} onChange={(e) => set({ notes: e.target.value })} />
              </Field>
            </div>
          </div>
          <Button type="submit" disabled={busy}>{t('listings.publish')}</Button>
        </form>
      </Card>

      <Section title={t('listings.mineTitle')}>
        {listings.state.kind !== 'success' ? (
          <LoadingOrError kind={listings.state.kind} message={listings.state.kind === 'error' ? errorMessage(listings.state.error) : undefined} onRetry={listings.retry} />
        ) : listings.state.data.length === 0 ? (
          <Empty>{t('listings.none')}</Empty>
        ) : (
          <div className="grid gap-4 md:grid-cols-2">
            {listings.state.data.map((l) => (
              <article key={l.id} className="rounded-2xl border border-stone-200 bg-white p-4 shadow-sm">
                <div className="flex items-start justify-between gap-2">
                  <p className="font-semibold">
                    {name(l.cropNameEn, l.cropNameKn)}{l.variety ? ` · ${l.variety}` : ''} · {t('trade.grade')} {t(`trade.grades.${l.qualityGrade}`)}
                  </p>
                  <StatusPill status={l.status} />
                </div>
                <dl className="mt-2 grid grid-cols-2 gap-2 text-sm">
                  <div><dt className="text-stone-500">{t('listings.remaining')}</dt><dd className="font-semibold tabular-nums">{formatQuantity(l.remainingQuintal)} / {formatQuantity(l.quantityQuintal)} {t('trade.q')}</dd></div>
                  <div><dt className="text-stone-500">{t('listings.askingPrice')}</dt><dd className="font-semibold">{l.askingPrice !== null ? formatRupees(l.askingPrice) : t('listings.openToOffers')}</dd></div>
                  <div><dt className="text-stone-500">{t('listings.availableFrom')}</dt><dd>{formatDate(l.availableFrom, i18n.language)}</dd></div>
                  <div><dt className="text-stone-500">{t('listings.openOffers')}</dt><dd className="font-semibold">{l.openOffers}</dd></div>
                </dl>
                {l.status === 'OPEN' && (
                  <Button variant="secondary" className={`${smallButton} mt-3`} onClick={() => withdraw(l.id)}>{t('listings.withdraw')}</Button>
                )}
              </article>
            ))}
          </div>
        )}
      </Section>

      {closedOffers.length > 0 && (
        <Section title={t('listings.pastOffers')}>
          <div className="grid gap-4 lg:grid-cols-2">
            {closedOffers.map((o) => <OfferCard key={o.id} offer={o} viewer="FARMER" onChanged={refresh} />)}
          </div>
        </Section>
      )}
    </div>
  )
}
