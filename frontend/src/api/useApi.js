import { useCallback, useEffect, useState } from 'react'
import { api } from './client'
import { useLive } from './live'

/**
 * GET `path` và tự tải lại khi `path` đổi. Request cũ bị hủy nên kết quả về muộn
 * không ghi đè kết quả mới. `path` = null thì không gọi.
 *
 * `live`: các loại dữ liệu ('orders', 'products') mà màn hình cần tự cập nhật khi máy khác vừa đổi.
 * Lần tải này chạy ngầm: không hiện "đang tải", và nếu lỗi thì giữ nguyên dữ liệu đang có.
 */
export function useApi(path, { live = [] } = {}) {
  const [state, setState] = useState({ path: null, version: -1, data: null, error: null })
  // `version` tăng ở mọi lần tải; `wanted` là lần gần nhất do người dùng yêu cầu
  const [request, setRequest] = useState({ version: 0, wanted: 0 })
  const reload = useCallback(() => setRequest((r) => ({ version: r.version + 1, wanted: r.version + 1 })), [])
  useLive(live, () => setRequest((r) => ({ ...r, version: r.version + 1 })))

  const { version, wanted } = request
  useEffect(() => {
    if (!path) return
    const controller = new AbortController()
    api
      .get(path, { signal: controller.signal })
      .then((data) => setState({ path, version, data, error: null }))
      .catch((err) => {
        if (err.name === 'AbortError') return
        setState((s) => (s.path === path && s.version >= wanted ? s : { path, version, data: s.data, error: err.message }))
      })
    return () => controller.abort()
  }, [path, version, wanted])

  const loading = Boolean(path) && (state.path !== path || state.version < wanted)
  return { data: state.data, error: loading ? null : state.error, loading, reload }
}
