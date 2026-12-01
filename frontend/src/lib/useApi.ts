import { useCallback, useEffect, useState } from 'react'

type State<T> =
  | { kind: 'loading' }
  | { kind: 'error'; error: Error }
  | { kind: 'success'; data: T }

/** Small helper hook: loads data, tracks loading/error/success, and allows retry. */
export function useApi<T>(load: (signal: AbortSignal) => Promise<T>) {
  const [state, setState] = useState<State<T>>({ kind: 'loading' })
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    setState({ kind: 'loading' })
    load(controller.signal)
      .then((data) => setState({ kind: 'success', data }))
      .catch((error: unknown) => {
        if (controller.signal.aborted) return
        setState({ kind: 'error', error: error instanceof Error ? error : new Error(String(error)) })
      })
    return () => controller.abort()
  }, [load, attempt])

  const retry = useCallback(() => setAttempt((n) => n + 1), [])
  return { state, retry }
}
