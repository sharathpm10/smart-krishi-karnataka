import { useTranslation } from 'react-i18next'

export function LanguageSwitch() {
  const { t, i18n } = useTranslation()
  const next = i18n.language === 'kn' ? 'en' : 'kn'
  return (
    <button
      onClick={() => void i18n.changeLanguage(next)}
      aria-label={t('nav.switchLanguageLabel')}
      className="min-h-11 rounded-full bg-white px-4 py-2 text-sm font-semibold text-green-800 hover:bg-green-50"
    >
      {t('nav.switchLanguage')}
    </button>
  )
}
