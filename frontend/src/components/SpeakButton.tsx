import { useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import type { TFunction } from 'i18next'
import { api, ApiError } from '../lib/api'

type Lang = 'en' | 'kn'

/**
 * Reads a short summary aloud.
 * 1. First choice: the device's OWN text-to-speech voice (Web Speech API). Nothing leaves the device.
 * 2. Kannada with no Kannada voice on the device: if the server has the optional online voice
 *    (Microsoft Azure Speech), the Kannada text is sent through our backend and the audio is played.
 *    The button then says that the online voice was used.
 * 3. Otherwise the button says there is no Kannada voice and offers English, instead of reading
 *    Kannada text with a wrong voice.
 *
 * `build` makes the text for a language, so the same summary can be read in English or Kannada.
 */
export function SpeakButton({ build, className = '' }: { build: (t: TFunction, lang: Lang) => string; className?: string }) {
  const { t, i18n } = useTranslation()
  const lang: Lang = i18n.language === 'kn' ? 'kn' : 'en'
  const supported = typeof window !== 'undefined' && 'speechSynthesis' in window && 'SpeechSynthesisUtterance' in window
  const [voices, setVoices] = useState<SpeechSynthesisVoice[]>([])
  const [speaking, setSpeaking] = useState(false)
  const [noVoice, setNoVoice] = useState(false)
  const current = useRef<SpeechSynthesisUtterance | null>(null)
  const audio = useRef<HTMLAudioElement | null>(null)
  const [cloud, setCloud] = useState<boolean | null>(null)   // null = not asked yet
  const [usedCloud, setUsedCloud] = useState(false)
  const [loading, setLoading] = useState(false)
  const [cloudError, setCloudError] = useState<string | null>(null)

  // Is the optional online Kannada voice set up on the server? (asked once per page)
  useEffect(() => {
    let live = true
    cloudStatus().then((ok) => live && setCloud(ok))
    return () => {
      live = false
      stopAudio(audio.current)
    }
  }, [])

  // Voices load in the background in most browsers.
  useEffect(() => {
    if (!supported) return
    const load = () => setVoices(window.speechSynthesis.getVoices())
    load()
    window.speechSynthesis.addEventListener('voiceschanged', load)
    return () => {
      window.speechSynthesis.removeEventListener('voiceschanged', load)
      window.speechSynthesis.cancel()
    }
  }, [supported])

  // Stop reading when the language changes. (Callers give the button a new `key` when the summary
  // changes, e.g. another crop, which also stops it because the old button unmounts.)
  useEffect(() => {
    setNoVoice(false)
    setUsedCloud(false)
    setCloudError(null)
    if (audio.current) {
      stopAudio(audio.current)
      audio.current = null
      setSpeaking(false)
    }
    if (supported && current.current) {
      window.speechSynthesis.cancel()
      current.current = null
      setSpeaking(false)
    }
  }, [lang, supported])

  if (!supported && !cloud) return <p className="text-sm text-stone-500">{t('speak.notSupported')}</p>

  const playCloud = async () => {
    setNoVoice(false)
    setCloudError(null)
    setLoading(true)
    try {
      const blob = await api.speakKannada(build(i18n.getFixedT('kn'), 'kn'))
      const url = URL.createObjectURL(blob)
      const a = new Audio(url)
      const done = () => {
        URL.revokeObjectURL(url)
        if (audio.current === a) {
          audio.current = null
          setSpeaking(false)
        }
      }
      a.onended = done
      a.onerror = done
      audio.current = a
      setUsedCloud(true)
      setSpeaking(true)
      await a.play()
    } catch (e) {
      setSpeaking(false)
      const code = e instanceof ApiError ? e.code : ''
      setCloudError(t(code === 'SPEECH_LIMIT' || code === 'SPEECH_QUOTA' ? 'speak.cloudBusy'
        : code === 'SPEECH_KEY_REFUSED' ? 'speak.cloudKey' : 'speak.cloudFailed'))
    } finally {
      setLoading(false)
    }
  }

  const voiceFor = (l: Lang) => {
    // Edge loads its online "Natural" voices late, so look again at click time.
    const list = supported && window.speechSynthesis.getVoices().length > voices.length
      ? window.speechSynthesis.getVoices() : voices
    return pick(list, l)
  }
  const pick = (voices: SpeechSynthesisVoice[], l: Lang) => voices.find((v) => v.lang.toLowerCase().startsWith(l === 'kn' ? 'kn' : 'en-in'))
    ?? (l === 'en' ? voices.find((v) => v.lang.toLowerCase().startsWith('en')) : undefined)

  const speak = (l: Lang) => {
    const voice = supported ? voiceFor(l) : undefined
    if (l === 'kn' && !voice) {
      if (cloud) {
        void playCloud()
        return
      }
      setNoVoice(true)
      return
    }
    if (!supported) return
    const synth = window.speechSynthesis
    synth.cancel()
    setNoVoice(false)
    const u = new SpeechSynthesisUtterance(build(i18n.getFixedT(l), l))
    u.lang = l === 'kn' ? 'kn-IN' : 'en-IN'
    if (voice) u.voice = voice
    u.rate = 0.9
    u.onend = u.onerror = () => {
      if (current.current === u) {
        current.current = null
        setSpeaking(false)
      }
    }
    current.current = u
    setSpeaking(true)
    synth.speak(u)
  }

  const stop = () => {
    stopAudio(audio.current)
    audio.current = null
    if (supported) window.speechSynthesis.cancel()
    current.current = null
    setSpeaking(false)
  }

  return (
    <div className={`flex flex-wrap items-center gap-3 ${className}`}>
      <button
        type="button"
        onClick={() => (speaking ? stop() : speak(lang))}
        aria-pressed={speaking}
        disabled={loading}
        className="inline-flex min-h-11 items-center gap-2 rounded-xl border border-green-700 bg-white px-4 py-2 text-base font-semibold text-green-800 hover:bg-green-50 focus:outline-none focus-visible:ring-4 focus-visible:ring-green-200"
      >
        <span aria-hidden="true">{loading ? '⏳' : speaking ? '⏹' : '🔊'}</span>
        {loading ? t('speak.loading') : speaking ? t('speak.stop') : t('speak.read')}
      </button>
      {usedCloud && !cloudError && <span className="text-xs text-stone-500">{t('speak.cloudUsed')}</span>}
      {cloudError && (
        <span className="text-sm text-amber-900" role="status">
          {cloudError}{' '}
          {supported && (
            <button type="button" className="font-semibold text-green-800 underline" onClick={() => speak('en')}>
              {t('speak.readEnglish')}
            </button>
          )}
        </span>
      )}
      {noVoice && (
        <span className="text-sm text-amber-900" role="status">
          {t('speak.noKannadaVoice')}{' '}
          <button type="button" className="font-semibold text-green-800 underline" onClick={() => speak('en')}>
            {t('speak.readEnglish')}
          </button>
        </span>
      )}
    </div>
  )
}

let statusPromise: Promise<boolean> | null = null
/** Asks the server once per page load whether the online Kannada voice is set up. */
function cloudStatus(): Promise<boolean> {
  statusPromise ??= api.speechStatus().then((s) => s.kannadaCloud).catch(() => {
    statusPromise = null
    return false
  })
  return statusPromise
}

function stopAudio(a: HTMLAudioElement | null) {
  if (!a) return
  a.pause()
  a.onended = null
  a.onerror = null
}

/** A price row reduced to what is read aloud. */
export interface SpokenPrice {
  nameEn: string
  nameKn: string
  modal: number
  daysOld: number
  demo: boolean
}

/** "Tomato prices. 1. Belagavi APMC: 4000 rupees per quintal, today's price. ..." (top 3 only). */
export function pricesSpeech(t: TFunction, lang: Lang, crop: { en: string; kn: string }, rows: SpokenPrice[]): string {
  const parts = [t('speak.pricesIntro', { crop: lang === 'kn' ? crop.kn : crop.en })]
  rows.slice(0, 3).forEach((r, i) => {
    const age = r.daysOld <= 0 ? t('speak.ageToday') : r.daysOld === 1 ? t('speak.ageYesterday') : t('speak.ageOld', { count: r.daysOld })
    parts.push(t('speak.priceItem', { n: i + 1, market: lang === 'kn' ? r.nameKn : r.nameEn, price: Math.round(r.modal), age }))
    if (r.demo) parts.push(t('speak.demo'))
  })
  if (rows.length > 3) parts.push(t('speak.more', { count: rows.length - 3 }))
  parts.push(t('speak.pricesEnd'))
  return parts.join(' ')
}
