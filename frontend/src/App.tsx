import { useEffect, useState } from 'react'
import { strings, type Language } from './i18n/strings'
import { StatusCard } from './components/StatusCard'
import { DistrictList } from './components/DistrictList'

const LANGUAGE_KEY = 'smartkrishi.language'

export default function App() {
  const [lang, setLang] = useState<Language>(() => (localStorage.getItem(LANGUAGE_KEY) === 'en' ? 'en' : 'kn'))
  const t = strings[lang]

  useEffect(() => {
    localStorage.setItem(LANGUAGE_KEY, lang)
    document.documentElement.lang = lang
    document.title = t.appName
  }, [lang, t.appName])

  return (
    <div className="min-h-screen">
      <header className="bg-green-700 text-white">
        <div className="mx-auto flex max-w-5xl items-center justify-between gap-4 px-4 py-4">
          <div className="flex items-center gap-3">
            <img src="/favicon.svg" alt="" className="h-9 w-9 rounded-lg ring-2 ring-white/30" />
            <span className="text-xl font-semibold">{t.appName}</span>
          </div>
          <button
            onClick={() => setLang(lang === 'kn' ? 'en' : 'kn')}
            className="rounded-full bg-white px-4 py-2 text-sm font-semibold text-green-800 hover:bg-green-50"
            aria-label="Switch language / ಭಾಷೆ ಬದಲಿಸಿ"
          >
            {t.switchLanguage}
          </button>
        </div>
      </header>

      <main className="mx-auto max-w-5xl space-y-6 px-4 py-8">
        <div>
          <p className="text-lg text-stone-700">{t.tagline}</p>
          <p className="mt-3 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900">{t.starterNote}</p>
        </div>
        <StatusCard t={t} lang={lang} />
        <DistrictList t={t} lang={lang} />
      </main>
    </div>
  )
}
