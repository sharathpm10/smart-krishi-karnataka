/*
 * Smart Krishi service worker (plain JavaScript, no library).
 *
 * What it saves on the device:
 *   1. The app itself (index.html, the built JS/CSS/fonts in /assets, icons), so it opens without internet.
 *   2. PUBLIC data only: crop and market lists, districts, prices, the price map, price history and weather.
 *      Each saved answer gets an "X-SK-Saved-At" time, so the app can say "saved copy from ...".
 *
 * What it never saves: logins, profiles, listings, orders, notifications, or anything that is not a GET.
 *
 * Rules:
 *   - Data:      network first; if there is no answer (offline, or the server is down), use the saved copy.
 *   - Pages:     network first; offline, open the saved app (index.html) and React shows the page.
 *   - /assets/*: saved copy first (file names contain a hash, so they never change).
 */
const VERSION = 'v0.16.0'
const APP_CACHE = `sk-app-${VERSION}`
const DATA_CACHE = 'sk-data-v1'
const APP_FILES = ['/', '/index.html', '/favicon.svg', '/manifest.webmanifest', '/icons/icon-192.png', '/icons/icon-512.png']
const PUBLIC_DATA = /^\/api\/(crops|markets|districts|prices\/(latest|map|history)|weather\/(district\/\d+|point))(\?|$)/

self.addEventListener('install', (event) => {
  event.waitUntil(
    (async () => {
      const cache = await caches.open(APP_CACHE)
      await cache.addAll(APP_FILES)
      // Also save the JS and CSS that index.html loads (their names change with every build).
      const html = await (await cache.match('/index.html', { ignoreVary: true })).text()
      const assets = [...html.matchAll(/(?:src|href)="(\/assets\/[^"]+)"/g)].map((m) => m[1])
      await cache.addAll(assets)
      await self.skipWaiting()
    })(),
  )
})

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k.startsWith('sk-app-') && k !== APP_CACHE).map((k) => caches.delete(k))))
      .then(() => self.clients.claim()),
  )
})

self.addEventListener('message', (event) => {
  // The app asks to forget saved data when someone logs out.
  if (event.data === 'CLEAR_DATA') event.waitUntil(caches.delete(DATA_CACHE))
  // The app sends the files it already loaded (fonts, JS chunks) so they work offline too.
  if (event.data && event.data.type === 'SAVE_ASSETS') {
    const urls = event.data.urls.filter((u) => new URL(u).origin === self.location.origin && new URL(u).pathname.startsWith('/assets/'))
    event.waitUntil(caches.open(APP_CACHE).then((c) => Promise.all(urls.map((u) => c.match(u, { ignoreVary: true }).then((hit) => hit || c.add(u).catch(() => {}))))))
  }
})

self.addEventListener('fetch', (event) => {
  const req = event.request
  if (req.method !== 'GET') return
  const url = new URL(req.url)
  if (url.origin !== self.location.origin) return // map tiles etc. go straight to the network

  if (url.pathname.startsWith('/api/')) {
    if (PUBLIC_DATA.test(url.pathname + url.search)) event.respondWith(dataNetworkFirst(req, url))
    return // everything else under /api is never cached
  }
  if (req.mode === 'navigate') {
    event.respondWith(
      fetch(req)
        .then((res) => {
          // keep the newest app page for offline use
          if (res.ok && res.headers.get('content-type')?.includes('text/html')) {
            const copy = res.clone()
            caches.open(APP_CACHE).then((c) => c.put('/index.html', copy))
          }
          return res
        })
        .catch(() => caches.match('/index.html', { ignoreVary: true })),
    )
    return
  }
  if (url.pathname.startsWith('/assets/') || url.pathname.startsWith('/icons/') || APP_FILES.includes(url.pathname)) {
    event.respondWith(cacheFirst(req))
  }
})

async function dataNetworkFirst(req, url) {
  const key = url.pathname + url.search // one copy per address, without the login header
  const cache = await caches.open(DATA_CACHE)
  try {
    const res = await fetch(req)
    if (res.ok) {
      const body = await res.clone().arrayBuffer()
      const headers = new Headers(res.headers)
      headers.set('X-SK-Saved-At', new Date().toISOString())
      await cache.put(key, new Response(body, { status: 200, headers }))
      return res
    }
    if (res.status < 500) return res // a real answer such as 401 or 404: pass it on
    const saved = await cache.match(key, { ignoreVary: true })
    return saved ?? res // the server is down (502/503/504): use the saved copy if we have one
  } catch (e) {
    const saved = await cache.match(key, { ignoreVary: true })
    if (saved) return saved
    throw e
  }
}

async function cacheFirst(req) {
  const cache = await caches.open(APP_CACHE)
  // ignoreVary: servers send "Vary: Origin", which would otherwise stop the saved copy from matching
  const hit = await cache.match(req.url, { ignoreVary: true })
  if (hit) return hit
  const res = await fetch(req)
  if (res.ok) cache.put(req, res.clone())
  return res
}
