import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { api, SESSION_EXPIRED_EVENT, tokenStore, type RegisterPayload, type User } from '../lib/api'

interface AuthState {
  user: User | null
  /** true while we check a saved token at start-up */
  initializing: boolean
  login: (phone: string, password: string) => Promise<User>
  register: (payload: RegisterPayload) => Promise<User>
  logout: () => void
}

const AuthContext = createContext<AuthState | null>(null)

/** Keeps track of who is logged in, for the whole app. */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null)
  const [initializing, setInitializing] = useState(() => tokenStore.get() !== null)

  const logout = useCallback(() => {
    tokenStore.clear()
    setUser(null)
  }, [])

  // On page load: if a token was saved, ask the backend who it belongs to.
  useEffect(() => {
    if (!tokenStore.get()) return
    const controller = new AbortController()
    api
      .me(controller.signal)
      .then(setUser)
      .catch((e: unknown) => {
        if (e instanceof DOMException && e.name === 'AbortError') return
        tokenStore.clear()
      })
      .finally(() => {
        if (!controller.signal.aborted) setInitializing(false)
      })
    return () => controller.abort()
  }, [])

  // If any request gets 401 (token expired), log out everywhere.
  useEffect(() => {
    window.addEventListener(SESSION_EXPIRED_EVENT, logout)
    return () => window.removeEventListener(SESSION_EXPIRED_EVENT, logout)
  }, [logout])

  const login = useCallback(async (phone: string, password: string) => {
    const res = await api.login(phone, password)
    tokenStore.set(res.token)
    setUser(res.user)
    return res.user
  }, [])

  const register = useCallback(async (payload: RegisterPayload) => {
    const res = await api.register(payload)
    tokenStore.set(res.token)
    setUser(res.user)
    return res.user
  }, [])

  const value = useMemo(() => ({ user, initializing, login, register, logout }), [user, initializing, login, register, logout])
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside <AuthProvider>')
  return ctx
}
