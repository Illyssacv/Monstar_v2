import { session } from './account'
import { logger } from './logger'

const BASE_URL = (import.meta.env.VITE_API_BASE_URL || '/api').replace(/\/+$/, '')

/** Ảnh tải lên có đường dẫn /api/..., đổi theo địa chỉ API nếu web chạy khác origin. */
export const imageSrc = (url: string) => (url.startsWith('/api/') ? BASE_URL + url.slice(4) : url)

export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

/** Câu báo lỗi cho khách từ giá trị bắt được trong `catch`. */
export const errorMessage = (err: unknown) => (err instanceof Error ? err.message : String(err))

async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  const token = session.get()
  let res
  try {
    res = await fetch(BASE_URL + path, {
      method,
      headers: {
        ...(body !== undefined && { 'Content-Type': 'application/json' }),
        ...(token && { Authorization: `Bearer ${token}` }),
      },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch (err) {
    logger.warn(`${method} không gọi được cửa hàng`, err)
    throw new ApiError(0, 'Không kết nối được cửa hàng. Bạn kiểm tra mạng rồi thử lại nhé.')
  }
  const data = await res.json().catch(() => null)
  if (res.ok && data) return data

  // Lỗi 5xx là chuyện của máy chủ, không đưa chi tiết kỹ thuật cho khách
  if (res.status < 500 && data?.error) throw new ApiError(res.status, data.error)
  logger.warn(`${method} trả ${res.status}, mã lỗi ${data?.requestId ?? 'không có'}`)
  const code = data?.requestId ? ` (mã lỗi ${data.requestId})` : ''
  throw new ApiError(res.status, `Cửa hàng đang gặp sự cố${code}. Bạn thử lại sau ít phút nhé.`)
}

export const api = {
  get: <T>(path: string) => request<T>('GET', path),
  post: <T>(path: string, body?: unknown) => request<T>('POST', path, body),
  put: <T>(path: string, body: unknown) => request<T>('PUT', path, body),
  delete: <T>(path: string) => request<T>('DELETE', path),
}
