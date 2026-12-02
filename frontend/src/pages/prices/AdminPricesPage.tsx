import { useCallback, useRef, useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { api, type ImportBatch, type ImportResult } from '../../lib/api'
import { useApi } from '../../lib/useApi'
import { demoCsv, downloadText, templateCsv } from '../../lib/priceCsv'
import { Alert, Button, Card, Field, Select, TextInput, useErrorMessage } from '../../components/ui'
import { LoadingOrError } from '../dashboards/DashboardParts'
import { DemoBadge } from './PricesPage'
import { PriceFeedSection } from './PriceFeedSection'

/** Admin: upload a price CSV, see every problem per line, and undo an upload. */
export function AdminPricesPage() {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const locale = kn ? 'kn-IN' : 'en-IN'
  const errorMessage = useErrorMessage()

  const loadRefs = useCallback(async (s: AbortSignal) => {
    const [sources, crops, markets] = await Promise.all([api.priceSources(s), api.crops(s), api.markets(s)])
    return { sources, crops, markets }
  }, [])
  const refs = useApi(loadRefs)
  const loadBatches = useCallback((s: AbortSignal) => api.adminImportBatches(s), [])
  const batches = useApi(loadBatches)

  const [sourceCode, setSourceCode] = useState('')
  const [reference, setReference] = useState('')
  const [file, setFile] = useState<File | null>(null)
  const fileInput = useRef<HTMLInputElement>(null)
  const [busy, setBusy] = useState(false)
  const [result, setResult] = useState<ImportResult | null>(null)
  const [message, setMessage] = useState<{ kind: 'success' | 'error'; text: string } | null>(null)

  async function submit(e: FormEvent) {
    e.preventDefault()
    setResult(null)
    setMessage(null)
    if (!file) {
      setMessage({ kind: 'error', text: t('adminPrices.chooseFile') })
      return
    }
    setBusy(true)
    try {
      const r = await api.adminImportPrices(file, sourceCode, reference)
      setResult(r)
      if (r.ok) {
        setFile(null)
        if (fileInput.current) fileInput.current.value = ''
        batches.retry()
      }
    } catch (err) {
      setMessage({ kind: 'error', text: errorMessage(err) })
    } finally {
      setBusy(false)
    }
  }

  async function undo(b: ImportBatch) {
    if (!window.confirm(t('adminPrices.undoConfirm', { n: b.pricesStillStored }))) return
    setMessage(null)
    try {
      const r = await api.adminUndoImport(b.id)
      setMessage({ kind: 'success', text: t('adminPrices.undone', { n: r.pricesRemoved }) })
      batches.retry()
    } catch (err) {
      setMessage({ kind: 'error', text: errorMessage(err) })
    }
  }

  if (refs.state.kind !== 'success')
    return <LoadingOrError kind={refs.state.kind} message={refs.state.kind === 'error' ? errorMessage(refs.state.error) : undefined} onRetry={refs.retry} />
  const { sources, crops, markets } = refs.state.data

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold sm:text-3xl">{t('adminPrices.title')}</h1>
        <p className="mt-1 text-stone-600">{t('adminPrices.intro')}</p>
      </div>

      <PriceFeedSection crops={crops} markets={markets} onImported={batches.retry} />

      <Card>
        <h2 className="mb-2 text-lg font-semibold">{t('adminPrices.rulesTitle')}</h2>
        <ul className="list-disc space-y-1 pl-5 text-stone-700">
          <li>{t('adminPrices.rule1')}</li>
          <li>{t('adminPrices.rule2')}</li>
          <li>{t('adminPrices.rule3')}</li>
          <li>{t('adminPrices.rule4')}</li>
        </ul>
        <div className="mt-4 flex flex-wrap gap-2">
          <Button variant="secondary" type="button" onClick={() => downloadText('price-template.csv', templateCsv())}>
            {t('adminPrices.template')}
          </Button>
          <Button variant="secondary" type="button" onClick={() => downloadText('prices-DEMO-sample.csv', demoCsv())}>
            {t('adminPrices.demoFile')}
          </Button>
        </div>
        <p className="mt-2 text-sm text-stone-500">{t('adminPrices.demoFileHint')}</p>
      </Card>

      <Card>
        <form onSubmit={submit} className="space-y-4" noValidate>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="source" label={t('adminPrices.source')}>
              <Select id="source" value={sourceCode} onChange={(e) => setSourceCode(e.target.value)} required>
                <option value="">—</option>
                {sources.filter((s) => s.code !== 'OGD_DATAGOVIN').map((s) => (
                  <option key={s.code} value={s.code}>
                    {s.demo ? `DEMO – ${s.name}` : s.name}
                  </option>
                ))}
              </Select>
            </Field>
            <Field id="file" label={t('adminPrices.file')} hint={t('adminPrices.fileHint')}>
              <input
                id="file"
                ref={fileInput}
                type="file"
                accept=".csv,text/csv"
                onChange={(e) => setFile(e.target.files?.[0] ?? null)}
                className="block w-full rounded-xl border border-stone-300 bg-white px-3 py-2.5 file:mr-3 file:rounded-lg file:border-0 file:bg-green-50 file:px-3 file:py-1.5 file:font-semibold file:text-green-800"
              />
            </Field>
          </div>
          <Field id="reference" label={t('adminPrices.reference')} hint={t('adminPrices.referenceHint')}>
            <TextInput id="reference" value={reference} maxLength={255} onChange={(e) => setReference(e.target.value)} />
          </Field>
          <Button type="submit" disabled={busy || !sourceCode}>
            {busy ? t('adminPrices.uploading') : t('adminPrices.upload')}
          </Button>
        </form>

        <div className="mt-4 space-y-3">
          {message && <Alert kind={message.kind}>{message.text}</Alert>}
          {result?.ok && (
            <Alert kind="success">{t('adminPrices.resultOk', { imported: result.rowsImported, duplicate: result.rowsDuplicate })}</Alert>
          )}
          {result && !result.ok && (
            <Alert kind="error">
              <p className="font-semibold">{t('adminPrices.resultErrors')}</p>
              <div className="mt-2 max-h-80 overflow-auto">
                <table className="w-full text-left text-sm">
                  <thead>
                    <tr>
                      <th className="py-1 pr-3">{t('adminPrices.line')}</th>
                      <th className="py-1 pr-3">{t('adminPrices.column')}</th>
                      <th className="py-1">{t('adminPrices.problem')}</th>
                    </tr>
                  </thead>
                  <tbody>
                    {result.errors.map((er, i) => (
                      <tr key={i} className="border-t border-red-100">
                        <td className="py-1 pr-3 tabular-nums">{er.line}</td>
                        <td className="py-1 pr-3 font-mono text-xs">{er.column ?? '–'}</td>
                        <td className="py-1">{i18n.exists(`rowErrors.${er.code}`) ? t(`rowErrors.${er.code}`) : er.code}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              {result.errorsTruncated && <p className="mt-2">{t('adminPrices.truncated')}</p>}
            </Alert>
          )}
        </div>
      </Card>

      <Card>
        <h2 className="mb-3 text-lg font-semibold">{t('adminPrices.batches')}</h2>
        {batches.state.kind !== 'success' ? (
          <LoadingOrError kind={batches.state.kind} message={batches.state.kind === 'error' ? errorMessage(batches.state.error) : undefined} onRetry={batches.retry} />
        ) : batches.state.data.length === 0 ? (
          <p className="text-stone-500">{t('adminPrices.noBatches')}</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[820px] text-left text-sm">
              <thead>
                <tr className="border-b border-stone-200 text-stone-600">
                  <th className="py-2 pr-3 font-semibold">{t('adminPrices.when')}</th>
                  <th className="px-3 py-2 font-semibold">{t('prices.source')}</th>
                  <th className="px-3 py-2 font-semibold">{t('adminPrices.reference2')}</th>
                  <th className="px-3 py-2 text-right font-semibold">{t('adminPrices.rows')}</th>
                  <th className="px-3 py-2 text-right font-semibold">{t('adminPrices.saved')}</th>
                  <th className="px-3 py-2 text-right font-semibold">{t('adminPrices.duplicates')}</th>
                  <th className="px-3 py-2 text-right font-semibold">{t('adminPrices.stored')}</th>
                  <th className="px-3 py-2 font-semibold">{t('adminPrices.by')}</th>
                  <th className="py-2 pl-3" />
                </tr>
              </thead>
              <tbody>
                {batches.state.data.map((b) => (
                  <tr key={b.id} className="border-b border-stone-100 align-top">
                    <td className="py-2 pr-3 whitespace-nowrap">{new Date(b.createdAt).toLocaleString(locale)}</td>
                    <td className="px-3 py-2">{b.demo ? <DemoBadge /> : b.sourceCode}</td>
                    <td className="px-3 py-2">
                      <p>{b.sourceReference}</p>
                      <p className="text-xs text-stone-500">{b.fileName}</p>
                    </td>
                    <td className="px-3 py-2 text-right tabular-nums">{b.rowsTotal}</td>
                    <td className="px-3 py-2 text-right tabular-nums">{b.rowsImported}</td>
                    <td className="px-3 py-2 text-right tabular-nums">{b.rowsDuplicate}</td>
                    <td className="px-3 py-2 text-right tabular-nums">{b.pricesStillStored}</td>
                    <td className="px-3 py-2">{b.uploadedByName ?? t('feed.auto')}</td>
                    <td className="py-2 pl-3 text-right">
                      <Button variant="secondary" className="min-h-9 px-3 py-1 text-sm" onClick={() => undo(b)}>
                        {t('adminPrices.undo')}
                      </Button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>

      <Card>
        <details>
          <summary className="cursor-pointer text-lg font-semibold">{t('adminPrices.codesTitle')}</summary>
          <p className="mt-2 text-sm text-stone-600">{t('adminPrices.codesHint')}</p>
          <div className="mt-3 grid gap-6 sm:grid-cols-2">
            <table className="text-left text-sm">
              <thead><tr className="border-b border-stone-200"><th className="py-1 pr-3">market_code</th><th className="py-1">{t('prices.market')}</th></tr></thead>
              <tbody>
                {markets.map((m) => (
                  <tr key={m.code} className="border-b border-stone-100">
                    <td className="py-1 pr-3 font-mono">{m.code}</td>
                    <td className="py-1">{kn ? `${m.nameKn} (${m.districtNameKn})` : `${m.nameEn} (${m.districtNameEn})`}</td>
                  </tr>
                ))}
              </tbody>
            </table>
            <table className="text-left text-sm">
              <thead><tr className="border-b border-stone-200"><th className="py-1 pr-3">crop_code</th><th className="py-1">{t('prices.crop')}</th></tr></thead>
              <tbody>
                {crops.map((c) => (
                  <tr key={c.code} className="border-b border-stone-100">
                    <td className="py-1 pr-3 font-mono">{c.code}</td>
                    <td className="py-1">{kn ? c.nameKn : c.nameEn}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </details>
      </Card>
    </div>
  )
}
