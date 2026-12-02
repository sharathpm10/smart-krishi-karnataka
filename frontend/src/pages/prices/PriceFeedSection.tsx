import { useCallback, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, type Crop, type FeedRun, type FeedUnmatched, type Market } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { Alert, Button, Card, Select, useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'

const IGNORE = 'ignore'

const statusStyle: Record<FeedRun['status'], string> = {
  OK: 'bg-green-50 text-green-800 ring-green-200',
  NO_DATA: 'bg-amber-50 text-amber-800 ring-amber-200',
  FAILED: 'bg-red-50 text-red-800 ring-red-200',
  RUNNING: 'bg-stone-100 text-stone-700 ring-stone-200',
}

/**
 * Admin: automatic daily prices from data.gov.in. Shows whether the key is set (never the key),
 * when the next run is, the last runs, and names from the feed that still need matching.
 */
export function PriceFeedSection({ crops, markets, onImported }: { crops: Crop[]; markets: Market[]; onImported: () => void }) {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const locale = kn ? 'kn-IN' : 'en-IN'
  const errorMessage = useErrorMessage()
  const load = useCallback((s: AbortSignal) => api.feedStatus(s), [])
  const feed = useApi(load)
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState<{ kind: 'success' | 'error' | 'warning'; text: string } | null>(null)
  const [choice, setChoice] = useState<Record<number, string>>({})

  async function runNow() {
    setBusy(true)
    setMessage(null)
    try {
      const run = await api.feedRunNow()
      setMessage({
        kind: run.status === 'FAILED' ? 'error' : run.status === 'NO_DATA' ? 'warning' : 'success',
        text: run.status === 'OK' ? t('feed.runOk', { count: run.rowsImported, duplicate: run.rowsDuplicate }) : (run.message ?? run.status),
      })
      feed.retry()
      if (run.rowsImported > 0) onImported()
    } catch (err) {
      setMessage({ kind: 'error', text: errorMessage(err) })
    } finally {
      setBusy(false)
    }
  }

  async function match(u: FeedUnmatched) {
    const value = choice[u.id]
    if (!value) return
    setMessage(null)
    try {
      await api.feedAddAlias(value === IGNORE
        ? { kind: u.kind, externalName: u.externalName, ignore: true }
        : { kind: u.kind, externalName: u.externalName, targetId: Number(value) })
      setMessage({ kind: 'success', text: t('feed.matched', { name: u.externalName }) })
      feed.retry()
    } catch (err) {
      setMessage({ kind: 'error', text: errorMessage(err) })
    }
  }

  async function removeAlias(id: number) {
    setMessage(null)
    try {
      await api.feedDeleteAlias(id)
      feed.retry()
    } catch (err) {
      setMessage({ kind: 'error', text: errorMessage(err) })
    }
  }

  if (feed.state.kind !== 'success')
    return (
      <Card>
        <LoadingOrError kind={feed.state.kind} message={feed.state.kind === 'error' ? errorMessage(feed.state.error) : undefined} onRetry={feed.retry} />
      </Card>
    )
  const f = feed.state.data
  const when = (iso: string) => new Date(iso).toLocaleString(locale, { dateStyle: 'medium', timeStyle: 'short' })
  const userAliases = f.aliases.filter((a) => !a.builtIn)

  return (
    <Card>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold">{t('feed.title')}</h2>
          <p className="mt-1 max-w-3xl text-stone-600">{t('feed.intro', { state: f.state })}</p>
        </div>
        <Button onClick={runNow} disabled={busy || !f.keyConfigured || f.running}>
          {busy || f.running ? t('feed.running') : t('feed.runNow')}
        </Button>
      </div>

      <dl className="mt-4 grid gap-3 sm:grid-cols-3">
        <div className="rounded-xl bg-stone-50 p-3">
          <dt className="text-sm text-stone-600">{t('feed.key')}</dt>
          <dd className={`mt-1 font-semibold ${f.keyConfigured ? 'text-green-800' : 'text-amber-800'}`}>
            {f.keyConfigured ? t('feed.keySet') : t('feed.keyMissing')}
          </dd>
        </div>
        <div className="rounded-xl bg-stone-50 p-3">
          <dt className="text-sm text-stone-600">{t('feed.next')}</dt>
          <dd className="mt-1 font-semibold">{f.nextRunAt ? when(f.nextRunAt) : '–'}</dd>
        </div>
        <div className="rounded-xl bg-stone-50 p-3">
          <dt className="text-sm text-stone-600">{t('feed.last')}</dt>
          <dd className="mt-1 font-semibold">
            {f.runs[0] ? `${when(f.runs[0].startedAt)} · ${t(`feed.status.${f.runs[0].status}`)}` : t('feed.never')}
          </dd>
        </div>
      </dl>

      <div className="mt-4 space-y-3">
        {!f.keyConfigured && <Alert kind="info">{t('feed.keyHelp')}</Alert>}
        {message && <Alert kind={message.kind}>{message.text}</Alert>}
        <p className="text-sm text-stone-500">{t('feed.honest')}</p>
      </div>

      {f.runs.length > 0 && (
        <div className="mt-5">
          <h3 className="mb-2 font-semibold">{t('feed.runs')}</h3>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[760px] text-left text-sm">
              <thead>
                <tr className="border-b border-stone-200 text-stone-600">
                  <th className="py-2 pr-3 font-semibold">{t('adminPrices.when')}</th>
                  <th className="px-3 py-2 font-semibold">{t('feed.how')}</th>
                  <th className="px-3 py-2 font-semibold">{t('feed.result')}</th>
                  <th className="px-3 py-2 text-right font-semibold">{t('feed.inState', { state: f.state })}</th>
                  <th className="px-3 py-2 text-right font-semibold">{t('adminPrices.saved')}</th>
                  <th className="px-3 py-2 text-right font-semibold">{t('adminPrices.duplicates')}</th>
                  <th className="px-3 py-2 text-right font-semibold">{t('feed.unmatchedCol')}</th>
                  <th className="px-3 py-2 text-right font-semibold">{t('feed.skipped')}</th>
                </tr>
              </thead>
              <tbody>
                {f.runs.map((r) => (
                  <tr key={r.id} className="border-b border-stone-100 align-top">
                    <td className="py-2 pr-3 whitespace-nowrap">{when(r.startedAt)}</td>
                    <td className="px-3 py-2">{r.trigger === 'AUTO' ? t('feed.auto') : t('feed.manual', { name: r.triggeredByName ?? '' })}</td>
                    <td className="px-3 py-2">
                      <span className={`inline-block rounded-full px-2 py-0.5 text-xs font-semibold ring-1 ${statusStyle[r.status]}`}>
                        {t(`feed.status.${r.status}`)}
                      </span>
                      {r.message && <p className="mt-1 max-w-xs text-xs text-stone-600">{r.message}</p>}
                    </td>
                    <td className="px-3 py-2 text-right tabular-nums">{r.recordsState}</td>
                    <td className="px-3 py-2 text-right tabular-nums">{r.rowsImported}</td>
                    <td className="px-3 py-2 text-right tabular-nums">{r.rowsDuplicate}</td>
                    <td className="px-3 py-2 text-right tabular-nums">{r.rowsUnmatched}</td>
                    <td className="px-3 py-2 text-right tabular-nums" title={t('feed.skippedHint')}>{r.rowsInvalid + r.rowsIgnored}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      <div className="mt-5">
        {f.unmatched.length === 0 ? (
          f.runs.length > 0 && <p className="text-sm text-stone-500">{t('feed.noUnmatched')}</p>
        ) : (
          <>
          <h3 className="font-semibold">{t('feed.unmatchedTitle', { count: f.unmatched.length })}</h3>
          <p className="mt-1 text-sm text-stone-600">{t('feed.unmatchedHint')}</p>
          <div className="mt-2 max-h-96 overflow-auto">
            <table className="w-full min-w-[640px] text-left text-sm">
              <thead>
                <tr className="border-b border-stone-200 text-stone-600">
                  <th className="py-2 pr-3 font-semibold">{t('feed.kind')}</th>
                  <th className="px-3 py-2 font-semibold">{t('feed.feedName')}</th>
                  <th className="px-3 py-2 text-right font-semibold">{t('feed.seen')}</th>
                  <th className="px-3 py-2 font-semibold">{t('feed.meansOurs')}</th>
                  <th className="py-2 pl-3" />
                </tr>
              </thead>
              <tbody>
                {f.unmatched.map((u) => {
                  const id = `match-${u.id}`
                  return (
                    <tr key={u.id} className="border-b border-stone-100">
                      <td className="py-2 pr-3">{u.kind === 'MARKET' ? t('prices.market') : t('prices.crop')}</td>
                      <td className="px-3 py-2">
                        <p className="font-medium">{u.externalName}</p>
                        {u.district && <p className="text-xs text-stone-500">{t('feed.district', { name: u.district })}</p>}
                      </td>
                      <td className="px-3 py-2 text-right tabular-nums">{u.seenCount}</td>
                      <td className="px-3 py-2">
                        <label htmlFor={id} className="sr-only">{t('feed.meansOurs')}</label>
                        <Select id={id} value={choice[u.id] ?? ''} onChange={(e) => setChoice({ ...choice, [u.id]: e.target.value })}>
                          <option value="">—</option>
                          <option value={IGNORE}>{u.kind === 'MARKET' ? t('feed.notOurMarket') : t('feed.notOurCrop')}</option>
                          {u.kind === 'MARKET'
                            ? markets.map((m) => <option key={m.id} value={m.id}>{kn ? m.nameKn : m.nameEn}</option>)
                            : crops.map((c) => <option key={c.id} value={c.id}>{kn ? c.nameKn : c.nameEn}</option>)}
                        </Select>
                      </td>
                      <td className="py-2 pl-3 text-right">
                        <Button variant="secondary" className="min-h-9 px-3 py-1 text-sm" disabled={!choice[u.id]} onClick={() => match(u)}>
                          {t('feed.save')}
                        </Button>
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
          </>
        )}
      </div>

      {userAliases.length > 0 && (
        <details className="mt-5">
          <summary className="cursor-pointer font-semibold">{t('feed.yourMatches', { count: userAliases.length })}</summary>
          <ul className="mt-2 divide-y divide-stone-100 text-sm">
            {userAliases.map((a) => (
              <li key={a.id} className="flex items-center justify-between gap-3 py-2">
                <span>
                  <span className="font-mono">{a.externalName}</span> →{' '}
                  {a.ignored ? t('feed.ignored') : (a.marketName ?? a.cropName)}
                </span>
                <Button variant="secondary" className="min-h-9 px-3 py-1 text-sm" onClick={() => removeAlias(a.id)}>
                  {t('feed.remove')}
                </Button>
              </li>
            ))}
          </ul>
        </details>
      )}
    </Card>
  )
}
