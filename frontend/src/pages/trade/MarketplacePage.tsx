import { useCallback, useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useAuth } from '../../auth/AuthContext'
import { api } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { formatDate, formatQuantity, formatRupees } from '../../lib/format'
import { Alert, Button, Card, Field, Select, useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'
import { MatchesSection } from '../insights/MatchesSection'
import { Empty, NoticeBox, OfferCard, Section, TermsForm, smallButton, useCropName, type Notice } from './TradeParts'

/** Buyer: browse open crop listings, make offers, follow negotiations. */
export function MarketplacePage() {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const { user } = useAuth()
  const name = useCropName()
  const errorMessage = useErrorMessage()
  const [notice, setNotice] = useState<Notice>(null)
  const [cropId, setCropId] = useState('')
  const [districtId, setDistrictId] = useState('')
  const [offering, setOffering] = useState<number | null>(null)

  const loadRefs = useCallback(async (s: AbortSignal) => {
    const [crops, districts] = await Promise.all([api.crops(s), api.districts(s)])
    return { crops, districts }
  }, [])
  const refs = useApi(loadRefs)
  const loadListings = useCallback(
    (s: AbortSignal) => api.browseListings(cropId ? Number(cropId) : undefined, districtId ? Number(districtId) : undefined, s),
    [cropId, districtId],
  )
  const listings = useApi(loadListings)
  const loadOffers = useCallback((s: AbortSignal) => api.myOffers(s), [])
  const offers = useApi(loadOffers)

  const sortedCrops = useMemo(() => {
    if (refs.state.kind !== 'success') return []
    return [...refs.state.data.crops].sort((a, b) => (kn ? a.nameKn.localeCompare(b.nameKn, 'kn') : a.nameEn.localeCompare(b.nameEn)))
  }, [refs.state, kn])

  const refresh = (n: Notice) => {
    setNotice(n)
    setOffering(null)
    listings.retry()
    offers.retry()
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  const pending = user?.status !== 'ACTIVE'
  const openOffers = offers.state.kind === 'success' ? offers.state.data.filter((o) => o.status === 'OPEN') : []
  const pastOffers = offers.state.kind === 'success' ? offers.state.data.filter((o) => o.status !== 'OPEN') : []

  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-2xl font-semibold sm:text-3xl">{t('market.title')}</h1>
        <p className="mt-1 text-stone-600">{t('market.intro')}</p>
      </div>
      {pending && <Alert kind="warning">{t('market.pending')}</Alert>}
      <NoticeBox notice={notice} />

      {openOffers.length > 0 && (
        <Section title={t('market.myOffers')}>
          <div className="grid gap-4 lg:grid-cols-2">
            {[...openOffers].sort((a, b) => Number(b.myTurn) - Number(a.myTurn)).map((o) => (
              <OfferCard key={o.id} offer={o} viewer="BUYER" onChanged={refresh} />
            ))}
          </div>
        </Section>
      )}

      {!pending && (
        <MatchesSection
          key={listings.state.kind === 'success' ? listings.state.data.length : 0}
          onPick={(id) => {
            setCropId('')
            setDistrictId('')
            setOffering(id)
            setTimeout(() => document.getElementById(`listing-${id}`)?.scrollIntoView({ behavior: 'smooth', block: 'center' }), 300)
          }}
        />
      )}

      <Section title={t('market.listingsTitle')}>
        <Card>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="filterCrop" label={t('prices.crop')}>
              <Select id="filterCrop" value={cropId} onChange={(e) => setCropId(e.target.value)}>
                <option value="">{t('market.allCrops')}</option>
                {sortedCrops.map((c) => <option key={c.id} value={c.id}>{kn ? c.nameKn : c.nameEn}</option>)}
              </Select>
            </Field>
            <Field id="filterDistrict" label={t('prices.district')}>
              <Select id="filterDistrict" value={districtId} onChange={(e) => setDistrictId(e.target.value)}>
                <option value="">{t('market.allDistricts')}</option>
                {refs.state.kind === 'success' && refs.state.data.districts.map((d) => <option key={d.id} value={d.id}>{kn ? d.nameKn : d.nameEn}</option>)}
              </Select>
            </Field>
          </div>
        </Card>
        {listings.state.kind !== 'success' ? (
          <LoadingOrError kind={listings.state.kind} message={listings.state.kind === 'error' ? errorMessage(listings.state.error) : undefined} onRetry={listings.retry} />
        ) : listings.state.data.length === 0 ? (
          <Empty>{t('market.none')}</Empty>
        ) : (
          <div className="grid gap-4 md:grid-cols-2">
            {listings.state.data.map((l) => (
              <article key={l.id} id={`listing-${l.id}`} className="rounded-2xl border border-stone-200 bg-white p-4 shadow-sm">
                <p className="text-lg font-semibold">
                  {name(l.cropNameEn, l.cropNameKn)}{l.variety ? ` · ${l.variety}` : ''}
                </p>
                <p className="text-sm text-stone-600">
                  {l.farmerName} · {l.village}, {kn ? l.districtNameKn : l.districtNameEn}
                </p>
                <dl className="mt-2 grid grid-cols-2 gap-2 text-sm">
                  <div><dt className="text-stone-500">{t('listings.remaining')}</dt><dd className="font-semibold tabular-nums">{formatQuantity(l.remainingQuintal)} {t('trade.q')}</dd></div>
                  <div><dt className="text-stone-500">{t('listings.askingPrice')}</dt><dd className="font-semibold">{l.askingPrice !== null ? `${formatRupees(l.askingPrice)}/${t('trade.q')}` : t('listings.openToOffers')}</dd></div>
                  <div><dt className="text-stone-500">{t('trade.grade')}</dt><dd>{t(`trade.grades.${l.qualityGrade}`)}</dd></div>
                  <div><dt className="text-stone-500">{t('listings.availableFrom')}</dt><dd>{formatDate(l.availableFrom, i18n.language)}</dd></div>
                </dl>
                {l.notes && <p className="mt-2 text-sm text-stone-700">“{l.notes}”</p>}
                <div className="mt-3">
                  {l.myOpenOfferId !== null ? (
                    <p className="text-sm font-semibold text-green-800">{t('market.alreadyOffered')}</p>
                  ) : offering === l.id ? (
                    <TermsForm
                      idPrefix={`offer-${l.id}`}
                      initialPrice={l.askingPrice}
                      initialQty={l.remainingQuintal}
                      maxQty={l.remainingQuintal}
                      submitLabel={t('market.sendOffer')}
                      onCancel={() => setOffering(null)}
                      onSubmit={async (terms) => {
                        await api.makeOffer(l.id, terms)
                        refresh({ kind: 'success', text: t('market.offerSent') })
                      }}
                    />
                  ) : (
                    <Button className={smallButton} disabled={pending} onClick={() => setOffering(l.id)}>{t('market.makeOffer')}</Button>
                  )}
                </div>
              </article>
            ))}
          </div>
        )}
      </Section>

      {pastOffers.length > 0 && (
        <Section title={t('market.pastOffers')}>
          <div className="grid gap-4 lg:grid-cols-2">
            {pastOffers.map((o) => <OfferCard key={o.id} offer={o} viewer="BUYER" onChanged={refresh} />)}
          </div>
        </Section>
      )}
    </div>
  )
}
