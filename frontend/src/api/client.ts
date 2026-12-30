import { logger } from '../lib/logger'

const BASE_URL = (import.meta.env.VITE_API_BASE_URL || '/api').replace(/\/+$/, '')

export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

/** Câu báo lỗi cho người dùng từ giá trị bắt được trong `catch`. */
export const errorMessage = (err: unknown) => (err instanceof Error ? err.message : String(err))

let token: string | null = null
let onUnauthorized: () => void = () => {}

export function setToken(value: string | null) {
  token = value
}

/** Ảnh tải lên có đường dẫn /api/..., đổi theo địa chỉ API nếu web chạy khác origin. */
export const imageSrc = (url: string) => (url.startsWith('/api/') ? BASE_URL + url.slice(4) : url)

/** Được gọi khi server trả 401 cho phiên hiện tại (token hết hạn / bị thu hồi). */
export function setOnUnauthorized(handler: () => void) {
  onUnauthorized = handler
}

/** { q: 'a b', status: '' } -> "?q=a+b" (bỏ qua giá trị rỗng) */
export function qs(params: Record<string, string | number | null | undefined>) {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value === null || value === undefined || String(value).trim() === '') continue
    search.set(key, String(value).trim())
  }
  const text = search.toString()
  return text ? `?${text}` : ''
}

/** Phần sau dấu "?" có thể chứa tên, số điện thoại khách nên không ghi log. */
const withoutQuery = (path: string) => path.split('?')[0]

async function request<T>(method: string, path: string, body?: unknown, { signal }: { signal?: AbortSignal } = {}): Promise<T> {
  const sentToken = token
  const headers: Record<string, string> = {}
  if (sentToken) headers.Authorization = `Bearer ${sentToken}`
  const file = body instanceof Blob ? body : null // ảnh gửi nguyên nội dung, còn lại gửi JSON
  if (body !== undefined) headers['Content-Type'] = file ? file.type : 'application/json'

  let res
  try {
    res = await fetch(BASE_URL + path, {
      method,
      headers,
      body: file ?? (body === undefined ? undefined : JSON.stringify(body)),
      signal,
    })
  } catch (err) {
    if (err instanceof Error && err.name === 'AbortError') throw err
    logger.warn(`${method} ${withoutQuery(path)} không gọi được`, err)
    throw new ApiError(0, 'Không kết nối được API server. Hãy kiểm tra backend đã chạy chưa.')
  }

  if (res.status === 204) return null as T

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

  // Lỗi 5xx đã được backend ghi kèm mã lỗi, ở đây chỉ để xem trong console
  if (res.status >= 500) logger.warn(`${method} ${withoutQuery(path)} trả ${res.status}`)
  else logger.debug(`${method} ${withoutQuery(path)} trả ${res.status}`)

  throw new ApiError(
    res.status,
    data?.error || `API server không phản hồi đúng (HTTP ${res.status}). Hãy kiểm tra backend đã chạy chưa.`,
  )
}

/** Tải một file từ API về máy. */
export async function download(path: string, fileName: string) {
  const res = await fetch(BASE_URL + path, { headers: { Authorization: `Bearer ${token}` } }).catch(() => null)
  if (!res) throw new ApiError(0, 'Không kết nối được API server. Hãy kiểm tra backend đã chạy chưa.')
  if (!res.ok) {
    const data = await res.json().catch(() => null)
    throw new ApiError(res.status, data?.error || `Không tải được file (HTTP ${res.status})`)
  }
  const url = URL.createObjectURL(await res.blob())
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  link.click()
  URL.revokeObjectURL(url)
}

/**
 * Đọc luồng sự kiện (Server-Sent Events) cho tới khi server đóng hoặc `signal` hủy.
 * Dùng fetch thay cho EventSource vì EventSource không gửi được header Authorization.
 */
export async function openEvents(onEvent: (name: string, data: string) => void, signal: AbortSignal) {
  const sentToken = token
  const res = await fetch(BASE_URL + '/events', { headers: { Authorization: `Bearer ${sentToken}` }, signal })
  if (!res.ok || !res.body) {
    if (res.status === 401 && sentToken === token) onUnauthorized()
    throw new ApiError(res.status, `Không mở được luồng sự kiện (HTTP ${res.status})`)
  }
  const reader = res.body.pipeThrough(new TextDecoderStream()).getReader()
  let buffer = ''
  for (;;) {
    const { done, value } = await reader.read()
    if (done) return
    const blocks = (buffer + value).split('\n\n')
    buffer = blocks.pop() ?? ''
    for (const block of blocks) {
      const field = (name: string) => block.match(new RegExp(`^${name}: ?(.*)$`, 'm'))?.[1]
      const name = field('event')
      if (name) onEvent(name, field('data') ?? '')
    }
  }
}

/** Mã ngẫu nhiên cho mỗi lần thanh toán, để gửi lại không bị bán hai lần. */
export const newRequestId = () =>
  Array.from(crypto.getRandomValues(new Uint8Array(16)), (b) => b.toString(16).padStart(2, '0')).join('')

/** `T` là kiểu dữ liệu server trả về, bỏ trống khi không dùng tới. */
export const api = {
  get: <T>(path: string, options?: { signal?: AbortSignal }) => request<T>('GET', path, undefined, options),
  post: <T = unknown>(path: string, body?: unknown) => request<T>('POST', path, body),
  put: <T = unknown>(path: string, body?: unknown) => request<T>('PUT', path, body),
  delete: <T = unknown>(path: string) => request<T>('DELETE', path),
}
