const BASE_URL = (import.meta.env.VITE_API_BASE_URL || '/api').replace(/\/+$/, '')

export class ApiError extends Error {
  constructor(status, message) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

let token = null
let onUnauthorized = () => {}

export function setToken(value) {
  token = value
}

/** Được gọi khi server trả 401 cho phiên hiện tại (token hết hạn / bị thu hồi). */
export function setOnUnauthorized(handler) {
  onUnauthorized = handler
}

/** { q: 'a b', status: '' } -> "?q=a+b" (bỏ qua giá trị rỗng) */
export function qs(params) {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value === null || value === undefined || String(value).trim() === '') continue
    search.set(key, String(value).trim())
  }
  const text = search.toString()
  return text ? `?${text}` : ''
}

async function request(method, path, body, { signal } = {}) {
  const sentToken = token
  const headers = {}
  if (sentToken) headers.Authorization = `Bearer ${sentToken}`
  if (body !== undefined) headers['Content-Type'] = 'application/json'

  let res
  try {
    res = await fetch(BASE_URL + path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      signal,
    })
  } catch (err) {
    if (err.name === 'AbortError') throw err
    throw new ApiError(0, 'Không kết nối được API server. Hãy kiểm tra backend đã chạy chưa.')
  }

  if (res.status === 204) return null

  const text = await res.text()
  let data = null
  try {
    data = text ? JSON.parse(text) : null
  } catch {
    // Không phải JSON: phản hồi đến từ proxy chứ không phải backend, xử lý bên dưới
  }

  if (res.ok && data !== null) return data

  // Chỉ kết thúc phiên nếu 401 thuộc về token đang dùng, không phải request cũ về muộn
  if (res.status === 401 && sentToken && sentToken === token) onUnauthorized()

  throw new ApiError(
    res.status,
    data?.error || `API server không phản hồi đúng (HTTP ${res.status}). Hãy kiểm tra backend đã chạy chưa.`,
  )
}

/**
 * Đọc luồng sự kiện (Server-Sent Events) cho tới khi server đóng hoặc `signal` hủy.
 * Dùng fetch thay cho EventSource vì EventSource không gửi được header Authorization.
 */
export async function openEvents(onEvent, signal) {
  const sentToken = token
  const res = await fetch(BASE_URL + '/events', { headers: { Authorization: `Bearer ${sentToken}` }, signal })
  if (!res.ok) {
    if (res.status === 401 && sentToken === token) onUnauthorized()
    throw new ApiError(res.status, `Không mở được luồng sự kiện (HTTP ${res.status})`)
  }
  const reader = res.body.pipeThrough(new TextDecoderStream()).getReader()
  let buffer = ''
  for (;;) {
    const { done, value } = await reader.read()
    if (done) return
    const blocks = (buffer + value).split('\n\n')
    buffer = blocks.pop()
    for (const block of blocks) {
      const field = (name) => block.match(new RegExp(`^${name}: ?(.*)$`, 'm'))?.[1]
      const name = field('event')
      if (name) onEvent(name, field('data') ?? '')
    }
  }
}

/** Mã ngẫu nhiên cho mỗi lần thanh toán, để gửi lại không bị bán hai lần. */
export const newRequestId = () =>
  Array.from(crypto.getRandomValues(new Uint8Array(16)), (b) => b.toString(16).padStart(2, '0')).join('')

export const api = {
  get: (path, options) => request('GET', path, undefined, options),
  post: (path, body) => request('POST', path, body),
  put: (path, body) => request('PUT', path, body),
  delete: (path) => request('DELETE', path),
}
