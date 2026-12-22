import { useCallback, useEffect, useState } from 'react'
import { api } from './client'

/**
 * GET `path` và tự tải lại khi `path` đổi. Request cũ bị hủy nên kết quả về muộn
 * không ghi đè kết quả mới. `path` = null thì không gọi.
 */
export function useApi(path) {
  const [state, setState] = useState({ path: null, version: -1, data: null, error: null })
  const [version, setVersion] = useState(0)
  const reload = useCallback(() => setVersion((v) => v + 1), [])

  useEffect(() => {
    if (!path) return
    const controller = new AbortController()
    api
      .get(path, { signal: controller.signal })
      .then((data) => setState({ path, version, data, error: null }))
      .catch((err) => {
        if (err.name === 'AbortError') return
        setState((s) => ({ path, version, data: s.data, error: err.message }))
      })
    return () => controller.abort()
  }, [path, version])

  const loading = Boolean(path) && (state.path !== path || state.version !== version)
  return { data: state.data, error: loading ? null : state.error, loading, reload }
}
