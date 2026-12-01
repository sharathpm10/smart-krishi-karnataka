import { useCallback, useState, type FormEvent } from 'react'
import { Link, Navigate, useNavigate } from 'react-router'
import { useTranslation } from 'react-i18next'
import { useAuth } from '../auth/AuthContext'
import { api, ApiError, DASHBOARD_PATH, type RegisterPayload } from '../lib/api'
import { useApi } from '../lib/useApi'
import { Alert, Button, Card, Field, Select, TextInput, useErrorMessage } from '../components/ui'

type SelfRole = RegisterPayload['role']
const ROLES: { role: SelfRole; icon: string }[] = [
  { role: 'FARMER', icon: '🌾' },
  { role: 'BUYER', icon: '🏪' },
  { role: 'TRANSPORTER', icon: '🚚' },
]

type FormState = Omit<RegisterPayload, 'role' | 'districtId'> & { districtId: string; confirmPassword: string }

const EMPTY: FormState = {
  fullName: '', phone: '', email: '', password: '', confirmPassword: '', districtId: '',
  preferredLanguage: 'kn', village: '', taluk: '', businessName: '', gstNumber: '',
  apmcLicenseNumber: '', drivingLicenseNumber: '',
}

export function RegisterPage() {
  const { t, i18n } = useTranslation()
  const { user, register } = useAuth()
  const navigate = useNavigate()
  const errorMessage = useErrorMessage()
  const loadDistricts = useCallback((signal: AbortSignal) => api.districts(signal), [])
  const { state: districts } = useApi(loadDistricts)

  const [role, setRole] = useState<SelfRole | null>(null)
  const [form, setForm] = useState<FormState>({ ...EMPTY, preferredLanguage: i18n.language === 'en' ? 'en' : 'kn' })
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  if (user) return <Navigate to={DASHBOARD_PATH[user.role]} replace />

  const set = (key: keyof FormState) => (e: { target: { value: string } }) =>
    setForm((f) => ({ ...f, [key]: e.target.value }))
  const err = (key: string) => fieldErrors[key]

  /** Same rules as the backend, checked early so users get instant feedback. */
  function validate(): Record<string, string> {
    const e: Record<string, string> = {}
    if (form.fullName.trim().length < 2) e.fullName = t('errors.NAME_LENGTH')
    if (!/^[6-9][0-9]{9}$/.test(form.phone)) e.phone = t('errors.PHONE_INVALID')
    if (form.email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email)) e.email = t('errors.EMAIL_INVALID')
    if (form.password.length < 8) e.password = t('errors.PASSWORD_LENGTH')
    else if (!/[A-Za-z]/.test(form.password) || !/[0-9]/.test(form.password)) e.password = t('errors.PASSWORD_WEAK')
    if (form.confirmPassword !== form.password) e.confirmPassword = t('errors.PASSWORD_MISMATCH')
    if (!form.districtId) e.districtId = t('errors.DISTRICT_INVALID')
    if (role === 'FARMER' && !form.village?.trim()) e.village = t('errors.MISSING_VILLAGE')
    if (role === 'BUYER' && !form.businessName?.trim()) e.businessName = t('errors.MISSING_BUSINESSNAME')
    if (role === 'BUYER' && form.gstNumber && !/^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$/.test(form.gstNumber.toUpperCase()))
      e.gstNumber = t('errors.GST_INVALID')
    if (role === 'TRANSPORTER' && !/^[A-Za-z]{2}[0-9 -]{11,16}$/.test(form.drivingLicenseNumber?.trim() ?? ''))
      e.drivingLicenseNumber = t('errors.LICENSE_INVALID')
    return e
  }

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    if (!role) return
    setFormError(null)
    const errors = validate()
    setFieldErrors(errors)
    if (Object.keys(errors).length > 0) {
      setFormError(t('errors.VALIDATION_FAILED'))
      return
    }
    const payload: RegisterPayload = {
      fullName: form.fullName.trim(),
      phone: form.phone,
      email: form.email?.trim() || undefined,
      password: form.password,
      role,
      districtId: Number(form.districtId),
      preferredLanguage: form.preferredLanguage,
      ...(role === 'FARMER' && { village: form.village, taluk: form.taluk || undefined }),
      ...(role === 'BUYER' && {
        businessName: form.businessName,
        gstNumber: form.gstNumber ? form.gstNumber.toUpperCase() : undefined,
        apmcLicenseNumber: form.apmcLicenseNumber || undefined,
      }),
      ...(role === 'TRANSPORTER' && { drivingLicenseNumber: form.drivingLicenseNumber }),
    }
    setSubmitting(true)
    try {
      const u = await register(payload)
      void i18n.changeLanguage(u.preferredLanguage)
      navigate(DASHBOARD_PATH[u.role], { replace: true, state: { justRegistered: true } })
    } catch (ex) {
      if (ex instanceof ApiError && ex.fieldErrors.length > 0) {
        setFieldErrors(Object.fromEntries(ex.fieldErrors.map((f) => [f.field, t(`errors.${f.code}`)])))
      }
      setFormError(errorMessage(ex))
    } finally {
      setSubmitting(false)
    }
  }

  // ---------- Step 1: choose role ----------
  if (!role) {
    return (
      <div className="mx-auto max-w-3xl">
        <h1 className="text-2xl font-semibold">{t('register.title')}</h1>
        <h2 className="mt-6 text-lg font-semibold text-stone-700">{t('register.chooseRole')}</h2>
        <div className="mt-4 grid gap-4 sm:grid-cols-3">
          {ROLES.map(({ role: r, icon }) => (
            <button
              key={r}
              onClick={() => setRole(r)}
              className="rounded-2xl border-2 border-stone-200 bg-white p-5 text-left shadow-sm transition hover:border-green-600 focus:outline-none focus-visible:ring-4 focus-visible:ring-green-200"
            >
              <span className="text-4xl" aria-hidden>{icon}</span>
              <p className="mt-3 text-lg font-semibold">{t(`roles.${r}`)}</p>
              <p className="mt-1 text-sm text-stone-600">{t(`roleDescriptions.${r}`)}</p>
            </button>
          ))}
        </div>
        <p className="mt-8 text-center text-stone-600">
          {t('register.haveAccount')}{' '}
          <Link to="/login" className="font-semibold text-green-800 underline">{t('register.loginLink')}</Link>
        </p>
      </div>
    )
  }

  // ---------- Step 2: details ----------
  return (
    <div className="mx-auto max-w-2xl">
      <button onClick={() => setRole(null)} className="mb-4 font-semibold text-green-800">← {t('common.back')}</button>
      <Card className="p-6 sm:p-8">
        <h1 className="text-2xl font-semibold">{t('register.title')}</h1>
        <p className="mt-1 text-stone-600">{t(`roles.${role}`)}</p>
        {role !== 'FARMER' && <div className="mt-4"><Alert kind="info">{t('register.verificationNote')}</Alert></div>}

        <form onSubmit={onSubmit} className="mt-6 space-y-5" noValidate>
          {formError && <Alert kind="error">{formError}</Alert>}

          <Field id="fullName" label={t('register.fullName')} error={err('fullName')}>
            <TextInput id="fullName" autoComplete="name" value={form.fullName} onChange={set('fullName')} invalid={!!err('fullName')} />
          </Field>

          <div className="grid gap-5 sm:grid-cols-2">
            <Field id="phone" label={t('register.phone')} error={err('phone')}>
              <TextInput id="phone" type="tel" inputMode="numeric" maxLength={10} autoComplete="tel"
                value={form.phone} onChange={(e) => setForm((f) => ({ ...f, phone: e.target.value.replace(/\D/g, '') }))}
                invalid={!!err('phone')} />
            </Field>
            <Field id="email" label={t('register.email')} optional error={err('email')}>
              <TextInput id="email" type="email" autoComplete="email" value={form.email} onChange={set('email')} invalid={!!err('email')} />
            </Field>
          </div>

          <div className="grid gap-5 sm:grid-cols-2">
            <Field id="password" label={t('register.password')} hint={t('register.passwordHint')} error={err('password')}>
              <TextInput id="password" type="password" autoComplete="new-password" value={form.password} onChange={set('password')} invalid={!!err('password')} />
            </Field>
            <Field id="confirmPassword" label={t('register.confirmPassword')} error={err('confirmPassword')}>
              <TextInput id="confirmPassword" type="password" autoComplete="new-password" value={form.confirmPassword} onChange={set('confirmPassword')} invalid={!!err('confirmPassword')} />
            </Field>
          </div>

          <div className="grid gap-5 sm:grid-cols-2">
            <Field id="districtId" label={t('register.district')} error={err('districtId')}>
              <Select id="districtId" value={form.districtId} onChange={set('districtId')} invalid={!!err('districtId')}>
                <option value="">{districts.kind === 'loading' ? t('common.loading') : t('register.chooseDistrict')}</option>
                {districts.kind === 'success' &&
                  [...districts.data]
                    .sort((a, b) => (i18n.language === 'kn' ? a.nameKn.localeCompare(b.nameKn, 'kn') : a.nameEn.localeCompare(b.nameEn)))
                    .map((d) => (
                      <option key={d.id} value={d.id}>{i18n.language === 'kn' ? `${d.nameKn} (${d.nameEn})` : d.nameEn}</option>
                    ))}
              </Select>
            </Field>
            <Field id="preferredLanguage" label={t('register.language')}>
              <Select id="preferredLanguage" value={form.preferredLanguage}
                onChange={(e) => setForm((f) => ({ ...f, preferredLanguage: e.target.value === 'en' ? 'en' : 'kn' }))}>
                <option value="kn">ಕನ್ನಡ</option>
                <option value="en">English</option>
              </Select>
            </Field>
          </div>

          {role === 'FARMER' && (
            <div className="grid gap-5 sm:grid-cols-2">
              <Field id="village" label={t('register.village')} error={err('village')}>
                <TextInput id="village" value={form.village} onChange={set('village')} invalid={!!err('village')} />
              </Field>
              <Field id="taluk" label={t('register.taluk')} optional>
                <TextInput id="taluk" value={form.taluk} onChange={set('taluk')} />
              </Field>
            </div>
          )}

          {role === 'BUYER' && (
            <>
              <Field id="businessName" label={t('register.businessName')} error={err('businessName')}>
                <TextInput id="businessName" autoComplete="organization" value={form.businessName} onChange={set('businessName')} invalid={!!err('businessName')} />
              </Field>
              <div className="grid gap-5 sm:grid-cols-2">
                <Field id="gstNumber" label={t('register.gstNumber')} optional error={err('gstNumber')}>
                  <TextInput id="gstNumber" maxLength={15} value={form.gstNumber}
                    onChange={(e) => setForm((f) => ({ ...f, gstNumber: e.target.value.toUpperCase() }))} invalid={!!err('gstNumber')} />
                </Field>
                <Field id="apmcLicenseNumber" label={t('register.apmcLicense')} optional>
                  <TextInput id="apmcLicenseNumber" value={form.apmcLicenseNumber} onChange={set('apmcLicenseNumber')} />
                </Field>
              </div>
            </>
          )}

          {role === 'TRANSPORTER' && (
            <Field id="drivingLicenseNumber" label={t('register.drivingLicense')} hint={t('register.drivingLicenseHint')} error={err('drivingLicenseNumber')}>
              <TextInput id="drivingLicenseNumber" value={form.drivingLicenseNumber}
                onChange={(e) => setForm((f) => ({ ...f, drivingLicenseNumber: e.target.value.toUpperCase() }))}
                invalid={!!err('drivingLicenseNumber')} />
            </Field>
          )}

          <p className="text-sm text-stone-500">{t('register.privacyNote')}</p>
          <Button type="submit" className="w-full" disabled={submitting}>
            {submitting ? t('register.submitting') : t('register.submit')}
          </Button>
        </form>
      </Card>
    </div>
  )
}
