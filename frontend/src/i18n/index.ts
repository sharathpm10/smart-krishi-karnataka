import i18n from 'i18next'
import { initReactI18next } from 'react-i18next'
import en from './locales/en.json'
import kn from './locales/kn.json'

/**
 * Kannada + English for the WHOLE app.
 * Every visible text lives in locales/kn.json and locales/en.json under the same key.
 * In a component:  const { t } = useTranslation();  t('login.title')
 */
export type Language = 'kn' | 'en'
export const LANGUAGE_KEY = 'smartkrishi.language'

const saved = localStorage.getItem(LANGUAGE_KEY)
const initial: Language = saved === 'en' ? 'en' : 'kn' // Kannada first

void i18n.use(initReactI18next).init({
  resources: { en: { translation: en }, kn: { translation: kn } },
  lng: initial,
  fallbackLng: 'en',
  interpolation: { escapeValue: false }, // React already escapes text
})

function applyLanguage(lang: string) {
  document.documentElement.lang = lang
  localStorage.setItem(LANGUAGE_KEY, lang)
}
applyLanguage(initial)
i18n.on('languageChanged', applyLanguage)

export default i18n
