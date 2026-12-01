import { useState, type FormEvent } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router'
import { useTranslation } from 'react-i18next'
import { useAuth } from '../auth/AuthContext'
import { DASHBOARD_PATH } from '../lib/api'
import { Alert, Button, Card, Field, TextInput, useErrorMessage } from '../components/ui'

export function LoginPage() {
  const { t } = useTranslation()
  const { user, login } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const errorMessage = useErrorMessage()

  const [phone, setPhone] = useState('')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  if (user) return <Navigate to={DASHBOARD_PATH[user.role]} replace />

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    setError(null)
    if (!/^[6-9][0-9]{9}$/.test(phone)) {
      setError(t('errors.PHONE_INVALID'))
      return
    }
    setSubmitting(true)
    try {
      const u = await login(phone, password)
      const from = (location.state as { from?: string } | null)?.from
      navigate(from && from.startsWith(DASHBOARD_PATH[u.role]) ? from : DASHBOARD_PATH[u.role], { replace: true })
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="mx-auto max-w-md">
      <Card className="p-6 sm:p-8">
        <h1 className="text-2xl font-semibold">{t('login.title')}</h1>
        <p className="mt-1 text-stone-600">{t('login.subtitle')}</p>
        <form onSubmit={onSubmit} className="mt-6 space-y-5" noValidate>
          {error && <Alert kind="error">{error}</Alert>}
          <Field id="phone" label={t('login.phone')}>
            <TextInput
              id="phone"
              type="tel"
              inputMode="numeric"
              autoComplete="tel"
              maxLength={10}
              placeholder={t('login.phonePlaceholder')}
              value={phone}
              onChange={(e) => setPhone(e.target.value.replace(/\D/g, ''))}
              required
            />
          </Field>
          <Field id="password" label={t('login.password')}>
            <div className="flex gap-2">
              <TextInput
                id="password"
                type={showPassword ? 'text' : 'password'}
                autoComplete="current-password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                required
              />
              <Button type="button" variant="secondary" onClick={() => setShowPassword((s) => !s)}>
                {showPassword ? t('common.hidePassword') : t('common.showPassword')}
              </Button>
            </div>
          </Field>
          <Button type="submit" className="w-full" disabled={submitting}>
            {submitting ? t('login.submitting') : t('login.submit')}
          </Button>
        </form>
        <p className="mt-6 text-center text-stone-600">
          {t('login.noAccount')}{' '}
          <Link to="/register" className="font-semibold text-green-800 underline">{t('login.registerLink')}</Link>
        </p>
      </Card>
    </div>
  )
}
