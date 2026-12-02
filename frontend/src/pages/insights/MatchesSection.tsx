import { useCallback } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { formatQuantity, formatRupees } from '../../lib/format'
import { useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'
import { Section } from '../trade/TradeParts'

/** Buyer: listings suggested by a transparent, rule-based score, with every reason shown. */
export function MatchesSection({ onPick }: { onPick: (listingId: number) => void }) {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const errorMessage = useErrorMessage()
  const load = useCallback((s: AbortSignal) => api.buyerMatches(s), [])
  const { state, retry } = useApi(load)

  if (state.kind !== 'success')
    return <LoadingOrError kind={state.kind} message={state.kind === 'error' ? errorMessage(state.error) : undefined} onRetry={retry} />
  const { matches, hasHistory } = state.data
  if (matches.length === 0) return null
  return (
    <Section title={t('matches.title')}>
      <p className="text-sm text-stone-600">{hasHistory ? t('matches.intro') : t('matches.introNoHistory')}</p>
      <div className="grid gap-3 md:grid-cols-2 lg:grid-cols-3">
        {matches.slice(0, 6).map((m) => (
          <button
            key={m.listingId}
            onClick={() => onPick(m.listingId)}
            className="rounded-2xl border border-green-200 bg-green-50 p-4 text-left transition hover:border-green-400 focus:outline-none focus-visible:ring-4 focus-visible:ring-green-200"
          >
            <div className="flex items-start justify-between gap-2">
              <p className="font-semibold">{kn ? m.cropNameKn : m.cropNameEn}{m.variety ? ` · ${m.variety}` : ''}</p>
              <span className="rounded-full bg-green-700 px-2.5 py-0.5 text-xs font-semibold text-white" title={t('matches.scoreHelp')}>
                {m.score}/100
              </span>
            </div>
            <p className="text-sm text-stone-600">
              {formatQuantity(m.remainingQuintal)} {t('trade.q')} · {m.askingPrice !== null ? `${formatRupees(m.askingPrice)}/${t('trade.q')}` : t('listings.openToOffers')} · {kn ? m.districtNameKn : m.districtNameEn}
            </p>
            <ul className="mt-2 space-y-0.5 text-xs text-stone-700">
              {m.reasons.map((r) => (
                <li key={r.code}>
                  {r.points !== null && <span className="font-semibold tabular-nums">+{r.points} </span>}
                  {t(`matches.reasons.${r.code}`, {
                    ...r.values,
                    marketPrice: typeof r.values.marketPrice === 'number' ? formatRupees(r.values.marketPrice) : '',
                    demo: r.values.demo ? ' (DEMO)' : '',
                  })}
                </li>
              ))}
            </ul>
          </button>
        ))}
      </div>
    </Section>
  )
}
