const BASE_URL = (import.meta.env.VITE_API_BASE_URL || '/api').replace(/\/+$/, '')

async function request(method, path, body) {
  let res
  try {
    res = await fetch(BASE_URL + path, {
      method,
      headers: body === undefined ? {} : { 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    throw new Error('Không kết nối được cửa hàng. Bạn kiểm tra mạng rồi thử lại nhé.')
  }
  const data = await res.json().catch(() => null)
  if (res.ok && data) return data

  // Lỗi 5xx là chuyện của máy chủ, không đưa chi tiết kỹ thuật cho khách
  const message = res.status < 500 && data?.error
  const err = new Error(message || 'Cửa hàng đang gặp sự cố. Bạn thử lại sau ít phút nhé.')
  err.status = res.status
  throw err
}

export const api = {
  get: (path) => request('GET', path),
  post: (path, body) => request('POST', path, body),
}
