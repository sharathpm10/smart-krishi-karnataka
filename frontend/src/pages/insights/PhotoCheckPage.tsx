import { useState, type ChangeEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert, Card } from '../../components/ui'

/**
 * Photo assistant: checks whether a crop photo is good enough to show buyers
 * (sharp, well lit, big enough). Everything runs IN THE BROWSER: the photo is not uploaded.
 *
 * It does NOT recognise diseases or grade quality: that needs a model trained on labelled
 * Karnataka crop photos, which this project does not have. The page says so.
 *
 * Measures (on a copy scaled to 400 px wide, grey levels 0-255):
 *   brightness  mean grey level             too dark < 60, too bright > 200
 *   contrast    standard deviation           flat < 30
 *   sharpness   variance of the Laplacian    blurry < 100 (a common rule of thumb)
 *   clipping    share of pixels at 0-5 or 250-255   > 15% = lost detail
 *   size        original width x height      small < 800 px on the long side
 * The limits are rules of thumb, shown on the page, not scientific constants.
 */
interface Result {
  width: number
  height: number
  brightness: number
  contrast: number
  sharpness: number
  clipped: number
  problems: string[]
}

const LIMITS = { dark: 60, bright: 200, contrast: 30, blur: 100, clipped: 15, minSide: 800 }

function analyse(img: HTMLImageElement): Result {
  const scale = Math.min(1, 400 / img.naturalWidth)
  const w = Math.max(3, Math.round(img.naturalWidth * scale))
  const h = Math.max(3, Math.round(img.naturalHeight * scale))
  const canvas = document.createElement('canvas')
  canvas.width = w
  canvas.height = h
  const ctx = canvas.getContext('2d', { willReadFrequently: true })!
  ctx.drawImage(img, 0, 0, w, h)
  const data = ctx.getImageData(0, 0, w, h).data
  const grey = new Float32Array(w * h)
  let sum = 0
  let clipped = 0
  for (let i = 0; i < w * h; i++) {
    const g = 0.299 * data[i * 4] + 0.587 * data[i * 4 + 1] + 0.114 * data[i * 4 + 2]
    grey[i] = g
    sum += g
    if (g <= 5 || g >= 250) clipped++
  }
  const mean = sum / grey.length
  let varSum = 0
  for (const g of grey) varSum += (g - mean) ** 2
  // Laplacian: 4 x centre - up - down - left - right
  const lap: number[] = []
  for (let y = 1; y < h - 1; y++) {
    for (let x = 1; x < w - 1; x++) {
      const i = y * w + x
      lap.push(4 * grey[i] - grey[i - 1] - grey[i + 1] - grey[i - w] - grey[i + w])
    }
  }
  const lapMean = lap.reduce((a, b) => a + b, 0) / lap.length
  const lapVar = lap.reduce((a, b) => a + (b - lapMean) ** 2, 0) / lap.length

  const r: Result = {
    width: img.naturalWidth,
    height: img.naturalHeight,
    brightness: Math.round(mean),
    contrast: Math.round(Math.sqrt(varSum / grey.length)),
    sharpness: Math.round(lapVar),
    clipped: Math.round((clipped / grey.length) * 100),
    problems: [],
  }
  if (Math.max(r.width, r.height) < LIMITS.minSide) r.problems.push('SMALL')
  if (r.brightness < LIMITS.dark) r.problems.push('DARK')
  if (r.brightness > LIMITS.bright) r.problems.push('BRIGHT')
  if (r.contrast < LIMITS.contrast) r.problems.push('FLAT')
  if (r.sharpness < LIMITS.blur) r.problems.push('BLURRY')
  if (r.clipped > LIMITS.clipped) r.problems.push('CLIPPED')
  return r
}

export function PhotoCheckPage() {
  const { t } = useTranslation()
  const [url, setUrl] = useState<string | null>(null)
  const [result, setResult] = useState<Result | null>(null)
  const [error, setError] = useState<string | null>(null)

  function choose(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    setResult(null)
    setError(null)
    if (!file) return
    if (!file.type.startsWith('image/')) {
      setError(t('photo.notImage'))
      return
    }
    if (url) URL.revokeObjectURL(url)
    const next = URL.createObjectURL(file)
    setUrl(next)
    const img = new Image()
    img.onload = () => setResult(analyse(img))
    img.onerror = () => setError(t('photo.notImage'))
    img.src = next
  }

  const rows: [string, string, boolean][] = result
    ? [
        [t('photo.size'), `${result.width} × ${result.height}`, result.problems.includes('SMALL')],
        [t('photo.brightness'), `${result.brightness} / 255`, result.problems.includes('DARK') || result.problems.includes('BRIGHT')],
        [t('photo.contrast'), String(result.contrast), result.problems.includes('FLAT')],
        [t('photo.sharpness'), String(result.sharpness), result.problems.includes('BLURRY')],
        [t('photo.clipped'), `${result.clipped}%`, result.problems.includes('CLIPPED')],
      ]
    : []

  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <div>
        <h1 className="text-2xl font-semibold sm:text-3xl">{t('photo.title')}</h1>
        <p className="mt-1 text-stone-600">{t('photo.intro')}</p>
      </div>
      <Alert kind="info">{t('photo.honest')}</Alert>
      <Card>
        <label htmlFor="photo" className="mb-2 block font-semibold">{t('photo.choose')}</label>
        <input id="photo" type="file" accept="image/*" capture="environment" onChange={choose}
          className="block w-full text-sm file:mr-4 file:rounded-xl file:border-0 file:bg-green-700 file:px-4 file:py-2.5 file:font-semibold file:text-white" />
        <p className="mt-2 text-sm text-stone-500">{t('photo.private')}</p>
        {error && <div className="mt-3"><Alert kind="error">{error}</Alert></div>}
      </Card>

      {url && result && (
        <Card className="space-y-4">
          <div className="grid gap-4 md:grid-cols-2">
            <img src={url} alt={t('photo.preview')} className="max-h-80 w-full rounded-xl object-contain bg-stone-100" />
            <div>
              <p className={`mb-3 text-lg font-semibold ${result.problems.length ? 'text-amber-800' : 'text-green-800'}`}>
                {result.problems.length ? t('photo.needsWork', { count: result.problems.length }) : t('photo.good')}
              </p>
              <dl className="space-y-1 text-sm">
                {rows.map(([label, value, bad]) => (
                  <div key={label} className="flex justify-between gap-3">
                    <dt className="text-stone-600">{label}</dt>
                    <dd className={`font-semibold tabular-nums ${bad ? 'text-amber-800' : ''}`}>{bad ? '⚠ ' : '✓ '}{value}</dd>
                  </div>
                ))}
              </dl>
            </div>
          </div>
          {result.problems.length > 0 && (
            <ul className="list-disc space-y-1 pl-5">
              {result.problems.map((p) => <li key={p}>{t(`photo.tips.${p}`)}</li>)}
            </ul>
          )}
          <details className="text-sm text-stone-600">
            <summary className="cursor-pointer font-semibold text-green-800">{t('photo.howTitle')}</summary>
            <p className="mt-2">{t('photo.howText', LIMITS)}</p>
          </details>
        </Card>
      )}
    </div>
  )
}
