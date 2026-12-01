import { useCallback, useMemo, useState } from 'react'
import { api } from '../lib/api'
import { useApi } from '../lib/useApi'
import type { Language, Strings } from '../i18n/strings'

interface Props {
  t: Strings
  lang: Language
}

export function DistrictList({ t, lang }: Props) {
  const load = useCallback((signal: AbortSignal) => api.districts(signal), [])
  const { state, retry } = useApi(load)
  const [query, setQuery] = useState('')

  const filtered = useMemo(() => {
    if (state.kind !== 'success') return []
    const q = query.trim().toLowerCase()
    return state.data.filter((d) => !q || d.nameEn.toLowerCase().includes(q) || d.nameKn.includes(q))
  }, [state, query])

  return (
    <section className="rounded-2xl border border-stone-200 bg-white p-5 shadow-sm">
      <h2 className="text-lg font-semibold">{t.districts}</h2>
      <p className="mb-4 text-sm text-stone-500">{t.districtsNote}</p>

      <label className="sr-only" htmlFor="district-search">{t.search}</label>
      <input
        id="district-search"
        type="search"
        value={query}
        onChange={(e) => setQuery(e.target.value)}
        placeholder={t.search}
        className="mb-4 w-full rounded-xl border border-stone-300 px-4 py-3 text-base outline-none focus:border-green-600 focus:ring-2 focus:ring-green-200"
      />

      {state.kind === 'loading' && <p className="py-6 text-stone-500">{t.loading}</p>}

      {state.kind === 'error' && (
        <div role="alert" className="rounded-xl bg-red-50 p-4 text-red-800">
          <p className="font-semibold">{t.backendError}</p>
          <button onClick={retry} className="mt-3 rounded-lg bg-red-700 px-4 py-2 text-sm font-semibold text-white">
            {t.retry}
          </button>
        </div>
      )}

      {state.kind === 'success' && filtered.length === 0 && <p className="py-6 text-stone-500">{t.noResults}</p>}

      {state.kind === 'success' && filtered.length > 0 && (
        <ul className="grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-3">
          {filtered.map((d) => (
            <li key={d.id} className="rounded-xl bg-stone-50 px-4 py-3">
              <p className="font-semibold">{lang === 'kn' ? d.nameKn : d.nameEn}</p>
              <p className="text-sm text-stone-500">{lang === 'kn' ? d.nameEn : d.nameKn}</p>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
