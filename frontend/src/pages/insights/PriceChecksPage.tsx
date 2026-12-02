import { useCallback, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { formatDate, formatRupees } from '../../lib/format'
import { Alert, Button, Card, useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'
import { DemoBadge } from '../prices/PricesPage'

const DAYS = [1, 7, 30]

/** Admin: recent prices that look unusual, so wrong uploads can be found and undone. */
export function PriceChecksPage() {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const errorMessage = useErrorMessage()
  const [days, setDays] = useState(7)
  const load = useCallback((s: AbortSignal) => api.adminAnomalies(days, s), [days])
  const { state, retry } = useApi(load)

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold sm:text-3xl">{t('checks.title')}</h1>
        <p className="mt-1 text-stone-600">{t('checks.intro')}</p>
      </div>
      <div className="flex flex-wrap gap-2" role="group">
        {DAYS.map((d) => (
          <Button key={d} variant={days === d ? 'primary' : 'secondary'} onClick={() => setDays(d)}>{t('checks.lastDays', { count: d })}</Button>
        ))}
      </div>
      {state.kind !== 'success' ? (
        <LoadingOrError kind={state.kind} message={state.kind === 'error' ? errorMessage(state.error) : undefined} onRetry={retry} />
      ) : (
        <>
          <Alert kind={state.data.flagged.length ? 'warning' : 'success'}>
            {t('checks.summary', { checked: state.data.checked, flagged: state.data.flagged.length, notChecked: state.data.notChecked })}
          </Alert>
          {state.data.flagged.length > 0 && (
            <Card>
              <div className="overflow-x-auto">
                <table className="w-full min-w-[760px] text-left text-sm">
                  <thead className="border-b border-stone-200 text-stone-500">
                    <tr>
                      <th className="py-2 pr-3">{t('forecast.date')}</th>
                      <th className="py-2 pr-3">{t('prices.crop')}</th>
                      <th className="py-2 pr-3">{t('prices.market')}</th>
                      <th className="py-2 pr-3 text-right">{t('prices.modal')}</th>
                      <th className="py-2 pr-3">{t('checks.source')}</th>
                      <th className="py-2">{t('checks.why')}</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-stone-100 align-top">
                    {state.data.flagged.map((f) => (
                      <tr key={f.priceId}>
                        <td className="py-2 pr-3 whitespace-nowrap">{formatDate(f.priceDate, i18n.language)}</td>
                        <td className="py-2 pr-3">{kn ? f.cropNameKn : f.cropNameEn} · {f.variety}</td>
                        <td className="py-2 pr-3">{kn ? f.marketNameKn : f.marketNameEn}</td>
                        <td className="py-2 pr-3 text-right font-semibold tabular-nums">{formatRupees(f.modalPrice)}</td>
                        <td className="py-2 pr-3">{f.demo ? <DemoBadge /> : f.sourceCode}</td>
                        <td className="py-2">
                          <ul className="space-y-0.5">
                            {f.reasons.map((r) => (
                              <li key={r}>
                                {t(`checks.reasons.${r}`, {
                                  z: r === 'FAR_FROM_MARKET_HISTORY' ? f.zHistory : f.zPeers,
                                  jump: f.jumpPercent,
                                })}
                              </li>
                            ))}
                          </ul>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </Card>
          )}
          <Card>
            <h2 className="mb-2 font-semibold">{t('checks.howTitle')}</h2>
            <p className="text-sm text-stone-700">{t('checks.howText', { z: state.data.zLimit, jump: state.data.jumpLimitPercent })}</p>
            <p className="mt-2 text-sm text-stone-600">{t('checks.whatToDo')}</p>
          </Card>
        </>
      )}
    </div>
  )
}
