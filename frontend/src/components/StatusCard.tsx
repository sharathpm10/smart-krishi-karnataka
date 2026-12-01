import { useCallback } from 'react'
import { useTranslation } from 'react-i18next'
import { api, type ComponentStatus } from '../lib/api'
import { useApi } from '../lib/useApi'
import { Card, useErrorMessage } from './ui'

function StatusRow({ label, status, optional }: { label: string; status: ComponentStatus; optional?: boolean }) {
  const { t } = useTranslation()
  const up = status.status === 'UP'
  return (
    <li className="flex items-start justify-between gap-4 py-3">
      <div>
        <p className="font-semibold">
          {label} {optional && <span className="text-sm font-normal text-stone-500">({t('common.optional')})</span>}
        </p>
        <p className="break-all text-sm text-stone-500">{status.detail}</p>
      </div>
      <span className={`shrink-0 rounded-full px-3 py-1 text-sm font-semibold ${up ? 'bg-green-100 text-green-800' : 'bg-amber-100 text-amber-900'}`}>
        {up ? `● ${t('system.up')}` : `○ ${t('system.down')}`}
      </span>
    </li>
  )
}

export function StatusCard() {
  const { t, i18n } = useTranslation()
  const errorMessage = useErrorMessage()
  const load = useCallback((signal: AbortSignal) => api.health(signal), [])
  const { state, retry } = useApi(load)

  return (
    <Card>
      <div className="mb-2 flex items-center justify-between">
        <h2 className="text-lg font-semibold">{t('system.title')}</h2>
        <button onClick={retry} className="rounded-lg px-3 py-1 text-sm font-semibold text-green-700 hover:bg-green-50">
          {t('common.refresh')}
        </button>
      </div>
      {state.kind === 'loading' && <p className="py-4 text-stone-500">{t('common.loading')}</p>}
      {state.kind === 'error' && <p className="py-4 font-medium text-red-700">{errorMessage(state.error)}</p>}
      {state.kind === 'success' && (
        <>
          <ul className="divide-y divide-stone-100">
            <StatusRow label={t('system.backend')} status={{ status: state.data.status, detail: `${state.data.service} v${state.data.version}` }} />
            <StatusRow label={t('system.database')} status={state.data.database} />
            <StatusRow label={t('system.mlService')} status={state.data.mlService} optional />
          </ul>
          <p className="mt-2 text-xs text-stone-500">
            {t('system.lastChecked')}: {new Date(state.data.timestamp).toLocaleString(i18n.language === 'kn' ? 'kn-IN' : 'en-IN')}
          </p>
        </>
      )}
    </Card>
  )
}
