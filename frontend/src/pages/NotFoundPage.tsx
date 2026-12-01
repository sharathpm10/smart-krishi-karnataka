import { Link } from 'react-router'
import { useTranslation } from 'react-i18next'
import { Card } from '../components/ui'

export function NotFoundPage() {
  const { t } = useTranslation()
  return (
    <Card className="mx-auto max-w-md text-center">
      <h1 className="text-2xl font-semibold">{t('notFound.title')}</h1>
      <p className="mt-2 text-stone-600">{t('notFound.text')}</p>
      <Link to="/" className="mt-4 inline-block font-semibold text-green-800 underline">{t('notFound.goHome')}</Link>
    </Card>
  )
}
