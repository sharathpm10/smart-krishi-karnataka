import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { formatDateTime } from '../lib/format'
import { useInstallPrompt, useOnline, useSavedCopyTime } from '../lib/pwa'

/** A strip under the header: offline, or showing data saved earlier on this device. */
export function OfflineBanner() {
  const { t, i18n } = useTranslation()
  const online = useOnline()
  const savedAt = useSavedCopyTime()
  if (online && !savedAt) return null
  return (
    <div role="status" className="border-b border-amber-300 bg-amber-50 px-4 py-2 text-center text-sm text-amber-900">
      {!online ? `📴 ${t('pwa.offline')} ` : `⚠ ${t('pwa.serverDown')} `}
      {savedAt ? t('pwa.savedCopy', { time: formatDateTime(savedAt, i18n.language) }) : t('pwa.nothingSaved')}
    </div>
  )
}

/** iPhone/iPad Safari has no install prompt: people add the app with Share > Add to Home Screen. */
function isIos(): boolean {
  return /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1)
}

function isInstalled(): boolean {
  return window.matchMedia('(display-mode: standalone)').matches || (navigator as Navigator & { standalone?: boolean }).standalone === true
}

/** "Install app" in the header: Chrome/Edge (Android, Windows) when the browser offers it, or steps for iPhone. */
export function InstallButton() {
  const { t } = useTranslation()
  const install = useInstallPrompt()
  const [showIos, setShowIos] = useState(false)
  const btn = 'rounded-lg bg-white/15 px-3 py-2 text-sm font-semibold hover:bg-white/25'
  if (install) {
    return (
      <button onClick={() => void install()} className={btn}>
        📲 {t('pwa.install')}
      </button>
    )
  }
  if (!isIos() || isInstalled()) return null
  return (
    <>
      <button onClick={() => setShowIos((v) => !v)} className={btn} aria-expanded={showIos}>
        📲 {t('pwa.install')}
      </button>
      {showIos && (
        <div role="dialog" aria-label={t('pwa.install')} className="fixed inset-x-3 bottom-3 z-[1000] rounded-2xl border border-stone-200 bg-white p-4 text-stone-900 shadow-xl">
          <p className="font-semibold">{t('pwa.iosTitle')}</p>
          <ol className="mt-2 list-decimal space-y-1 pl-5 text-sm">
            <li>{t('pwa.iosStep1')}</li>
            <li>{t('pwa.iosStep2')}</li>
            <li>{t('pwa.iosStep3')}</li>
          </ol>
          <button onClick={() => setShowIos(false)} className="mt-3 rounded-lg bg-green-700 px-4 py-2 text-sm font-semibold text-white">
            {t('pwa.ok')}
          </button>
        </div>
      )}
    </>
  )
}
