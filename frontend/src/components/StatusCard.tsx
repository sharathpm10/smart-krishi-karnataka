import { useCallback } from 'react'
import { api, type ComponentStatus } from '../lib/api'
import { useApi } from '../lib/useApi'
import type { Language, Strings } from '../i18n/strings'

interface Props {
  t: Strings
  lang: Language
}

function StatusRow({ label, status, t, optional }: { label: string; status: ComponentStatus; t: Strings; optional?: boolean }) {
  const up = status.status === 'UP'
  return (
    <li className="flex items-start justify-between gap-4 py-3">
      <div>
        <p className="font-semibold">
          {label} {optional && <span className="text-sm font-normal text-stone-500">({t.optional})</span>}
        </p>
        <p className="text-sm text-stone-500 break-all">{status.detail}</p>
      </div>
      <span
        className={`shrink-0 rounded-full px-3 py-1 text-sm font-semibold ${
          up ? 'bg-green-100 text-green-800' : 'bg-amber-100 text-amber-900'
        }`}
      >
        {up ? `● ${t.up}` : `○ ${t.down}`}
      </span>
    </li>
  )
}

export function StatusCard({ t, lang }: Props) {
  const load = useCallback((signal: AbortSignal) => api.health(signal), [])
  const { state, retry } = useApi(load)

  return (
    <section className="rounded-2xl border border-stone-200 bg-white p-5 shadow-sm">
      <div className="mb-2 flex items-center justify-between">
        <h2 className="text-lg font-semibold">{t.systemStatus}</h2>
        <button onClick={retry} className="rounded-lg px-3 py-1 text-sm font-semibold text-green-700 hover:bg-green-50">
          {t.refresh}
        </button>
      </div>

      {state.kind === 'loading' && <p className="py-6 text-stone-500">{t.loading}</p>}

      {state.kind === 'error' && (
        <div role="alert" className="rounded-xl bg-red-50 p-4 text-red-800">
          <p className="font-semibold">{t.backendError}</p>
          <p className="mt-1 text-sm">{state.error.message}</p>
          <button onClick={retry} className="mt-3 rounded-lg bg-red-700 px-4 py-2 text-sm font-semibold text-white">
            {t.retry}
          </button>
        </div>
      )}

      {state.kind === 'success' && (
        <>
          <ul className="divide-y divide-stone-100">
            <StatusRow label={t.backend} status={{ status: state.data.status, detail: `${state.data.service} v${state.data.version}` }} t={t} />
            <StatusRow label={t.database} status={state.data.database} t={t} />
            <StatusRow label={t.mlService} status={state.data.mlService} t={t} optional />
          </ul>
          <p className="mt-2 text-xs text-stone-500">
            {t.lastChecked}: {new Date(state.data.timestamp).toLocaleString(lang === 'kn' ? 'kn-IN' : 'en-IN')}
          </p>
        </>
      )}
    </section>
  )
}
