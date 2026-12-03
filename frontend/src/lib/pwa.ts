/**
 * Install-on-phone and offline support (PWA).
 * The service worker itself is public/sw.js. It runs only in a production build
 * (npm run build, then npm run preview or nginx), because in `npm run dev` saved copies would hide code changes.
 */
import { useEffect, useState } from 'react'

export const SAVED_COPY_EVENT = 'smartkrishi:saved-copy'
export const FRESH_DATA_EVENT = 'smartkrishi:fresh-data'

export function registerServiceWorker() {
  if (!('serviceWorker' in navigator) || !import.meta.env.PROD) return
  window.addEventListener('load', () => {
    navigator.serviceWorker
      .register('/sw.js')
      .then(() => navigator.serviceWorker.ready)
      .then((reg) => {
        // Files loaded before the service worker started (fonts, JS chunks) are saved for offline use too.
        const urls = performance.getEntriesByType('resource').map((e) => e.name)
        reg.active?.postMessage({ type: 'SAVE_ASSETS', urls })
      })
      .catch(() => {
        // Not fatal: the app works online without it (e.g. on plain http from another device).
      })
  })
}

/** On logout: forget saved prices and weather on this device. */
export function clearSavedData() {
  navigator.serviceWorker?.controller?.postMessage('CLEAR_DATA')
}

/** true while the browser says it has a network connection. */
export function useOnline(): boolean {
  const [online, setOnline] = useState(() => navigator.onLine)
  useEffect(() => {
    const on = () => setOnline(true)
    const off = () => setOnline(false)
    window.addEventListener('online', on)
    window.addEventListener('offline', off)
    return () => {
      window.removeEventListener('online', on)
      window.removeEventListener('offline', off)
    }
  }, [])
  return online
}

/** When the last data came from a saved copy: its time. null when the last data was fresh. */
export function useSavedCopyTime(): string | null {
  const [savedAt, setSavedAt] = useState<string | null>(null)
  useEffect(() => {
    const saved = (e: Event) => setSavedAt((e as CustomEvent<string>).detail)
    const fresh = () => setSavedAt(null)
    window.addEventListener(SAVED_COPY_EVENT, saved)
    window.addEventListener(FRESH_DATA_EVENT, fresh)
    return () => {
      window.removeEventListener(SAVED_COPY_EVENT, saved)
      window.removeEventListener(FRESH_DATA_EVENT, fresh)
    }
  }, [])
  return savedAt
}

interface InstallPromptEvent extends Event {
  prompt: () => Promise<void>
  userChoice: Promise<{ outcome: 'accepted' | 'dismissed' }>
}

let deferred: InstallPromptEvent | null = null
const listeners = new Set<() => void>()
if (typeof window !== 'undefined') {
  window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault() // we show our own "Install app" button instead of the browser's mini bar
    deferred = e as InstallPromptEvent
    listeners.forEach((l) => l())
  })
  window.addEventListener('appinstalled', () => {
    deferred = null
    listeners.forEach((l) => l())
  })
}

/** Chrome/Edge on Android, Windows: offers to install. Returns null when the browser has not offered it. */
export function useInstallPrompt(): (() => Promise<void>) | null {
  const [, force] = useState(0)
  useEffect(() => {
    const l = () => force((n) => n + 1)
    listeners.add(l)
    return () => {
      listeners.delete(l)
    }
  }, [])
  if (!deferred) return null
  return async () => {
    const e = deferred
    if (!e) return
    await e.prompt()
    await e.userChoice
    deferred = null
    listeners.forEach((l) => l())
  }
}
