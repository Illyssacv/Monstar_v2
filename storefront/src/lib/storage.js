/** localStorage có thể bị chặn hoặc chứa dữ liệu hỏng, khi đó web vẫn phải chạy. */
export function load(key, fallback) {
  try {
    return JSON.parse(localStorage.getItem(key)) ?? fallback
  } catch {
    return fallback
  }
}

export function save(key, value) {
  try {
    localStorage.setItem(key, JSON.stringify(value))
  } catch {
    // Không lưu được thì chỉ mất khi tải lại trang
  }
}

const ORDERS_KEY = 'monstaring.shop.orders'

/** Các đơn đã đặt trên trình duyệt này: [{ token, code, createdAt, total }] */
export const savedOrders = () => load(ORDERS_KEY, [])

export function rememberOrder(o) {
  const entry = { token: o.trackingToken, code: o.code, createdAt: o.createdAt, total: o.finalAmount }
  save(ORDERS_KEY, [entry, ...savedOrders()].slice(0, 30))
}
