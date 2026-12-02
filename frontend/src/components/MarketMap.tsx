import { useEffect, useRef } from 'react'
import L from 'leaflet'
import 'leaflet/dist/leaflet.css'

/**
 * A small wrapper around Leaflet with OpenStreetMap tiles.
 * Markers are plain circles (no image files), so they work with the strict CSP.
 * Popup text is built with DOM text nodes, never as HTML, so names from the database
 * can never inject markup.
 */
export interface MapPoint {
  id: number
  lat: number
  lng: number
  /** fill colour; null = hollow (no data) */
  color: string | null
  radius: number
  /** dashed outline, used for DEMO prices */
  dashed?: boolean
  /** thick amber outline, used for old prices */
  warn?: boolean
  /** gold ring + permanent label, used for the best market */
  highlight?: string
  /** popup lines; the first one is shown bold */
  lines: string[]
}

export interface MapOrigin {
  lat: number
  lng: number
  label: string
}

interface Props {
  points: MapPoint[]
  origin?: MapOrigin
  /** dashed straight line from the origin to this point id */
  lineTo?: number
  /** open this point's popup (e.g. when picked from the list) */
  focusId?: number | null
  ariaLabel: string
  className?: string
}

/** Five shades of green, light (low) to dark (high). */
export const SHADES = ['#d9f99d', '#a3e635', '#4ade80', '#16a34a', '#14532d']

/** Cut points that split the values into five groups of about the same size (quintiles). */
export function bands(values: number[]): number[] {
  const sorted = [...values].sort((a, b) => a - b)
  if (sorted.length === 0) return []
  return [1, 2, 3, 4].map((k) => sorted[Math.min(sorted.length - 1, Math.floor((k * sorted.length) / 5))])
}

/** Which of the five groups a value falls in (0 = lowest). */
export function bandOf(value: number, cuts: number[]): number {
  let i = 0
  while (i < cuts.length && value >= cuts[i]) i++
  return i
}

const KARNATAKA: L.LatLngBoundsExpression = [
  [11.5, 74.0],
  [18.5, 78.6],
]

export function MarketMap({ points, origin, lineTo, focusId, ariaLabel, className = '' }: Props) {
  const box = useRef<HTMLDivElement>(null)
  const map = useRef<L.Map | null>(null)
  const layer = useRef<L.LayerGroup | null>(null)
  const markers = useRef(new Map<number, L.CircleMarker>())

  // Create the map once.
  useEffect(() => {
    if (!box.current || map.current) return
    const m = L.map(box.current, { scrollWheelZoom: false, minZoom: 5, maxZoom: 14, zoomSnap: 0.25 })
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
    }).addTo(m)
    m.fitBounds(KARNATAKA)
    layer.current = L.layerGroup().addTo(m)
    map.current = m
    return () => {
      m.remove()
      map.current = null
      layer.current = null
    }
  }, [])

  // Redraw the markers whenever the data changes.
  useEffect(() => {
    const m = map.current
    const g = layer.current
    if (!m || !g) return
    g.clearLayers()
    markers.current.clear()

    for (const p of points) {
      const marker = L.circleMarker([p.lat, p.lng], {
        radius: p.radius,
        color: p.highlight ? '#b45309' : p.warn ? '#d97706' : p.color ? '#14532d' : '#78716c',
        weight: p.highlight ? 4 : p.warn ? 3 : 1.5,
        dashArray: p.dashed ? '4 3' : undefined,
        fillColor: p.color ?? '#ffffff',
        fillOpacity: p.color ? 0.9 : 0.6,
      })
      marker.bindPopup(popup(p.lines))
      if (p.highlight) {
        marker.bindTooltip(p.highlight, { permanent: true, direction: 'top', offset: [0, -p.radius], className: 'font-semibold' })
      }
      marker.addTo(g)
      markers.current.set(p.id, marker)
    }
    // draw the highest-priority markers last, so they stay on top
    for (const p of points) if (p.highlight) markers.current.get(p.id)?.bringToFront()

    const bounds = L.latLngBounds([])
    if (origin) {
      const o = L.circleMarker([origin.lat, origin.lng], {
        radius: 8, color: '#1e3a8a', weight: 3, fillColor: '#3b82f6', fillOpacity: 1,
      })
      o.bindTooltip(origin.label, { permanent: true, direction: 'bottom', offset: [0, 8] })
      o.addTo(g)
      bounds.extend([origin.lat, origin.lng])
      const target = points.find((p) => p.id === lineTo)
      if (target) {
        L.polyline([[origin.lat, origin.lng], [target.lat, target.lng]], { color: '#b45309', weight: 3, dashArray: '6 6' }).addTo(g)
      }
      for (const p of points) bounds.extend([p.lat, p.lng])
      if (bounds.isValid()) m.fitBounds(bounds, { padding: [40, 40], maxZoom: 10 })
    }
  }, [points, origin, lineTo])

  useEffect(() => {
    if (focusId == null) return
    const marker = markers.current.get(focusId)
    if (marker && map.current) {
      map.current.setView(marker.getLatLng(), Math.max(map.current.getZoom(), 9))
      marker.openPopup()
    }
  }, [focusId])

  return <div ref={box} role="region" aria-label={ariaLabel} className={`z-0 h-[480px] w-full rounded-xl sm:h-[560px] ${className}`} />
}

function popup(lines: string[]): HTMLElement {
  const div = document.createElement('div')
  lines.forEach((text, i) => {
    const p = document.createElement('p')
    p.textContent = text
    p.style.margin = i === 0 ? '0 0 4px' : '0'
    if (i === 0) p.style.fontWeight = '600'
    div.appendChild(p)
  })
  return div
}
