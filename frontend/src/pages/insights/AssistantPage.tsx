import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { useTranslation } from 'react-i18next'
import { api, type AssistantAnswer } from '../../lib/api'
import { formatDate, formatRupees } from '../../lib/format'
import { Button, Card, TextInput, useErrorMessage } from '../../components/ui'
import { DemoBadge } from '../prices/PricesPage'

interface Turn {
  question: string
  answer?: AssistantAnswer
  error?: string
}

const EXAMPLES = ['ex1', 'ex2', 'ex3', 'ex4', 'ex5']

/**
 * A simple helper that answers from the app's own data (rule-based, no AI service).
 * The backend finds the intent and the numbers; this page writes the sentence in the user's language.
 */
export function AssistantPage() {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const [turns, setTurns] = useState<Turn[]>([])
  const [text, setText] = useState('')
  const [busy, setBusy] = useState(false)
  const end = useRef<HTMLDivElement>(null)

  useEffect(() => {
    end.current?.scrollIntoView({ behavior: 'smooth', block: 'end' })
  }, [turns])

  async function ask(question: string) {
    const q = question.trim()
    if (!q || busy) return
    setText('')
    setBusy(true)
    setTurns((ts) => [...ts, { question: q }])
    try {
      const answer = await api.assistantChat(q)
      setTurns((ts) => ts.map((x, i) => (i === ts.length - 1 ? { ...x, answer } : x)))
    } catch (e) {
      setTurns((ts) => ts.map((x, i) => (i === ts.length - 1 ? { ...x, error: errorMessage(e) } : x)))
    } finally {
      setBusy(false)
    }
  }

  function submit(e: FormEvent) {
    e.preventDefault()
    void ask(text)
  }

  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <div>
        <h1 className="text-2xl font-semibold sm:text-3xl">{t('assistant.title')}</h1>
        <p className="mt-1 text-stone-600">{t('assistant.intro')}</p>
      </div>

      <Card className="space-y-4">
        {turns.length === 0 && <p className="text-stone-500">{t('assistant.empty')}</p>}
        {turns.map((turn, i) => (
          <div key={i} className="space-y-2">
            <p className="ml-auto w-fit max-w-[85%] rounded-2xl rounded-br-sm bg-green-700 px-4 py-2 text-white">{turn.question}</p>
            <div className="w-fit max-w-[95%] rounded-2xl rounded-bl-sm bg-stone-100 px-4 py-3">
              {turn.error ? <p className="text-red-800">{turn.error}</p> : turn.answer ? <AnswerView a={turn.answer} /> : <p className="text-stone-500">{t('common.loading')}</p>}
            </div>
          </div>
        ))}
        <div ref={end} />
      </Card>

      <div className="flex flex-wrap gap-2">
        {EXAMPLES.map((k) => (
          <button key={k} onClick={() => void ask(t(`assistant.examples.${k}`))} disabled={busy}
            className="rounded-full border border-green-300 bg-white px-3 py-1.5 text-sm text-green-900 hover:bg-green-50 disabled:opacity-50">
            {t(`assistant.examples.${k}`)}
          </button>
        ))}
      </div>

      <form onSubmit={submit} className="flex gap-2">
        <label htmlFor="question" className="sr-only">{t('assistant.placeholder')}</label>
        <TextInput id="question" maxLength={300} value={text} placeholder={t('assistant.placeholder')} onChange={(e) => setText(e.target.value)} />
        <Button type="submit" disabled={busy || !text.trim()}>{t('assistant.send')}</Button>
      </form>
      <p className="text-xs text-stone-500">{t('assistant.limits')}</p>
    </div>
  )
}

function AnswerView({ a }: { a: AssistantAnswer }) {
  const { t, i18n } = useTranslation()
  const kn = i18n.language === 'kn'
  const crop = a.crop ? (kn ? a.crop.nameKn : a.crop.nameEn) : ''
  const where = a.district ? (kn ? a.district.nameKn : a.district.nameEn) : ''

  if (a.needCrop) return <p>{t('assistant.needCrop')}</p>
  switch (a.intent) {
    case 'PRICE':
      if (!a.prices?.length) return <p>{t('assistant.noPrices', { crop, where: where ? ` (${where})` : '' })}</p>
      return (
        <div className="space-y-1">
          <p>{t('assistant.pricesIntro', { crop, where: where ? ` (${where})` : '' })}</p>
          <ul className="space-y-1">
            {a.prices.map((p) => (
              <li key={`${p.marketId}-${p.variety}-${p.sourceCode}`}>
                <strong>{kn ? p.marketNameKn : p.marketNameEn}</strong>: {formatRupees(p.modalPrice)}/{t('trade.q')}{' '}
                <span className="text-sm text-stone-600">({formatDate(p.priceDate, i18n.language)}, {p.sourceCode})</span>{' '}
                {p.demo && <DemoBadge />}
              </li>
            ))}
          </ul>
          <Link to="/prices" className="text-sm font-semibold text-green-800 underline">{t('assistant.openPrices')}</Link>
        </div>
      )
    case 'FORECAST': {
      if (a.mlDown) return <p>{t('assistant.mlDown')}</p>
      if (a.noData || !a.forecast) return <p>{t('assistant.noPrices', { crop, where: '' })}</p>
      const f = a.forecast
      if (!f.ok || !f.forecast?.length) return <p>{t('forecast.notEnough', { have: f.pointsUsed ?? 0, need: f.minPoints ?? 14 })}</p>
      const last = f.forecast[f.forecast.length - 1]
      const mape = f.backtest?.find((b) => b.model === f.model)?.mape
      return (
        <div className="space-y-1">
          <p>
            {t('assistant.forecast', {
              crop,
              market: kn ? f.marketNameKn : f.marketNameEn,
              date: formatDate(last.date, i18n.language, false),
              price: formatRupees(last.price),
              low: formatRupees(last.low),
              high: formatRupees(last.high),
            })}
          </p>
          {mape !== undefined && <p className="text-sm text-stone-600">{t('assistant.forecastError', { mape })}</p>}
          {f.demoDaysUsed > 0 && <p className="text-sm text-amber-800">{t('forecast.demoWarning', { demo: f.demoDaysUsed, total: f.demoDaysUsed + f.realDaysUsed })}</p>}
          <p className="text-sm text-stone-600">{t('forecast.disclaimer')}</p>
        </div>
      )
    }
    case 'WHERE_TO_SELL':
      return (
        <p>
          {t('assistant.whereToSell')} <Link to="/net-return" className="font-semibold text-green-800 underline">{t('nav.netReturn')}</Link>
        </p>
      )
    case 'MY_ORDERS': {
      if (!a.orders) return <p>{t('assistant.notForRole')}</p>
      const count = (s: string) => a.orders?.find((o) => o.status === s)?.n ?? 0
      return (
        <p>
          {t('assistant.orders', { confirmed: count('CONFIRMED'), delivered: count('DELIVERED'), cancelled: count('CANCELLED') })}{' '}
          <Link to="/orders" className="font-semibold text-green-800 underline">{t('nav.orders')}</Link>
        </p>
      )
    }
    case 'MY_OFFERS': {
      if (a.waitingForYou === null || a.waitingForYou === undefined) return <p>{t('assistant.notForRole')}</p>
      return (
        <p>
          {t('assistant.offers', { count: a.waitingForYou })}{' '}
          <Link to={a.role === 'BUYER' ? '/buyer/market' : '/farmer/listings'} className="font-semibold text-green-800 underline">
            {a.role === 'BUYER' ? t('nav.market') : t('nav.listings')}
          </Link>
        </p>
      )
    }
    default:
      return <p>{t('assistant.help')}</p>
  }
}
