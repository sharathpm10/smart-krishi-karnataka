import type { ButtonHTMLAttributes, InputHTMLAttributes, ReactNode, SelectHTMLAttributes } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError, type UserStatus } from '../lib/api'

/** Small shared building blocks so every page looks consistent. */

export function Card({ children, className = '' }: { children: ReactNode; className?: string }) {
  return <section className={`rounded-2xl border border-stone-200 bg-white p-5 shadow-sm ${className}`}>{children}</section>
}

type ButtonProps = ButtonHTMLAttributes<HTMLButtonElement> & { variant?: 'primary' | 'secondary' | 'danger' | 'ghost' }

export function Button({ variant = 'primary', className = '', ...props }: ButtonProps) {
  const styles = {
    primary: 'bg-green-700 text-white hover:bg-green-800 disabled:bg-green-300',
    secondary: 'border border-stone-300 bg-white text-stone-800 hover:bg-stone-50 disabled:text-stone-400',
    danger: 'bg-red-700 text-white hover:bg-red-800 disabled:bg-red-300',
    ghost: 'text-green-800 hover:bg-green-50',
  }[variant]
  return (
    <button
      className={`inline-flex min-h-11 items-center justify-center rounded-xl px-5 py-2.5 text-base font-semibold transition focus:outline-none focus-visible:ring-4 focus-visible:ring-green-200 disabled:cursor-not-allowed ${styles} ${className}`}
      {...props}
    />
  )
}

interface FieldProps {
  id: string
  label: string
  error?: string
  hint?: string
  optional?: boolean
  children: ReactNode
}

/** Label + input + hint + error message, with accessible links between them. */
export function Field({ id, label, error, hint, optional, children }: FieldProps) {
  const { t } = useTranslation()
  return (
    <div className="space-y-1.5">
      <label htmlFor={id} className="block font-semibold text-stone-800">
        {label} {optional && <span className="text-sm font-normal text-stone-500">({t('common.optional')})</span>}
      </label>
      {children}
      {hint && !error && <p id={`${id}-hint`} className="text-sm text-stone-500">{hint}</p>}
      {error && <p id={`${id}-error`} role="alert" className="text-sm font-medium text-red-700">{error}</p>}
    </div>
  )
}

const inputClass = (invalid: boolean) =>
  `w-full rounded-xl border bg-white px-4 py-3 text-base outline-none transition focus:ring-4 ${
    invalid ? 'border-red-500 focus:ring-red-100' : 'border-stone-300 focus:border-green-600 focus:ring-green-100'
  }`

export function TextInput({ invalid = false, className = '', ...props }: InputHTMLAttributes<HTMLInputElement> & { invalid?: boolean }) {
  return <input className={`${inputClass(invalid)} ${className}`} aria-invalid={invalid} {...props} />
}

export function Select({ invalid = false, ...props }: SelectHTMLAttributes<HTMLSelectElement> & { invalid?: boolean }) {
  return <select className={inputClass(invalid)} aria-invalid={invalid} {...props} />
}

export function Alert({ kind, children }: { kind: 'error' | 'info' | 'success' | 'warning'; children: ReactNode }) {
  const styles = {
    error: 'border-red-200 bg-red-50 text-red-800',
    info: 'border-sky-200 bg-sky-50 text-sky-900',
    success: 'border-green-200 bg-green-50 text-green-900',
    warning: 'border-amber-200 bg-amber-50 text-amber-900',
  }[kind]
  return (
    <div role={kind === 'error' ? 'alert' : 'status'} className={`rounded-xl border px-4 py-3 ${styles}`}>
      {children}
    </div>
  )
}

export function StatusBadge({ status }: { status: UserStatus }) {
  const { t } = useTranslation()
  const styles: Record<UserStatus, string> = {
    ACTIVE: 'bg-green-100 text-green-800',
    PENDING_VERIFICATION: 'bg-amber-100 text-amber-900',
    SUSPENDED: 'bg-red-100 text-red-800',
    REJECTED: 'bg-stone-200 text-stone-700',
  }
  return <span className={`inline-block rounded-full px-3 py-1 text-sm font-semibold ${styles[status]}`}>{t(`status.${status}`)}</span>
}

/** Turns any error into a translated message using the backend's error code. */
export function useErrorMessage() {
  const { t, i18n } = useTranslation()
  return (error: unknown): string => {
    let code = error instanceof ApiError ? error.code : 'UNKNOWN'
    // Offline and this page's data was never saved on the device (it was not opened online before).
    if (code === 'NETWORK' && !navigator.onLine) code = 'OFFLINE_NOT_SAVED'
    const key = `errors.${code}`
    return i18n.exists(key) ? t(key) : t('errors.UNKNOWN')
  }
}
