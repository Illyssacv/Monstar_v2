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

export const api = {
  get: (path, options) => request('GET', path, undefined, options),
  post: (path, body) => request('POST', path, body),
  put: (path, body) => request('PUT', path, body),
  delete: (path) => request('DELETE', path),
}
