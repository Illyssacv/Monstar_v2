const BASE_URL = (import.meta.env.VITE_API_BASE_URL || '/api').replace(/\/+$/, '')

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
  let res
  try {
    res = await fetch(BASE_URL + path, {
      method,
      headers: body === undefined ? {} : { 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    throw new ApiError(0, 'Không kết nối được cửa hàng. Bạn kiểm tra mạng rồi thử lại nhé.')
  }
  const data = await res.json().catch(() => null)
  if (res.ok && data) return data

  // Lỗi 5xx là chuyện của máy chủ, không đưa chi tiết kỹ thuật cho khách
  const message = res.status < 500 && data?.error
  throw new ApiError(res.status, message || 'Cửa hàng đang gặp sự cố. Bạn thử lại sau ít phút nhé.')
}

export const api = {
  get: <T>(path: string) => request<T>('GET', path),
  post: <T>(path: string, body?: unknown) => request<T>('POST', path, body),
}
