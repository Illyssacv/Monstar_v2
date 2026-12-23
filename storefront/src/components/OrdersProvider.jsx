import { useCallback, useMemo, useState } from 'react'
import { Link, useLocation } from 'react-router'
import { api } from '../lib/api'
import { notify, notifyPermission } from '../lib/notify'
import { isOpen, isUnseen, markOf, ORDER_LABELS, OrdersContext } from '../lib/orders'
import { load, save } from '../lib/storage'
import { useAutoRefresh } from '../lib/useAutoRefresh'

const KEY = 'monstaring.shop.orders'
const MAX_SAVED = 30
const MAX_WATCHED = 5

/** Nhớ các đơn đã đặt, theo dõi đơn chưa xong và báo khi cửa hàng đổi trạng thái. */
export function OrdersProvider({ children }) {
  const { pathname } = useLocation()
  const [orders, setOrders] = useState(() => load(KEY, []))
  const [news, setNews] = useState(null) // { token, text }

  // Đọc lại từ localStorage trước khi ghi, vì khách có thể mở nhiều tab
  const update = useCallback((change) => {
    const next = change(load(KEY, [])).slice(0, MAX_SAVED)
    save(KEY, next)
    setOrders(next)
  }, [])
  const patch = useCallback(
    (token, values) => update((list) => list.map((o) => (o.token === token ? { ...o, ...values } : o))),
    [update],
  )

  async function check(saved) {
    const path = `/orders/${saved.token}`
    if (path === pathname && document.visibilityState === 'visible') return // trang đơn đang mở tự cập nhật
    let order
    try {
      order = await api.get(`/shop${path}`)
    } catch (err) {
      if (err.status === 404) patch(saved.token, { status: 'REMOVED', mark: null })
      return // lỗi mạng: thử lại lần sau
    }
    const { status } = order
    const mark = markOf(order)
    if (mark === saved.mark) return
    if (!saved.mark) return patch(saved.token, { status, mark, seen: mark }) // đơn lưu từ bản web cũ
    patch(saved.token, { status, mark })
    const text = `Đơn ${saved.code}: ${status === saved.status ? order.updates[0].message : ORDER_LABELS[status]}`
    setNews({ token: saved.token, text })
    notify('Mon Staring', text, path)
  }

  const watched = orders.filter((o) => !o.status || isOpen(o.status)).slice(0, MAX_WATCHED)
  useAutoRefresh(() => watched.forEach(check), watched.length ? 30 : 0, notifyPermission() === 'granted')

  const value = useMemo(
    () => ({
      orders,
      unseen: orders.filter(isUnseen).length,
      remember: (o) =>
        update((list) => [
          {
            token: o.trackingToken,
            code: o.code,
            createdAt: o.createdAt,
            total: o.finalAmount,
            status: o.status,
            mark: markOf(o),
            seen: markOf(o),
          },
          ...list.filter((x) => x.token !== o.trackingToken),
        ]),
      markSeen: (o) => patch(o.trackingToken, { status: o.status, mark: markOf(o), seen: markOf(o) }),
    }),
    [orders, update, patch],
  )

  return (
    <OrdersContext value={value}>
      {children}
      <div className="news" role="status">
        {news && pathname !== `/orders/${news.token}` && (
          <div className="news-box">
            <Link to={`/orders/${news.token}`} onClick={() => setNews(null)}>
              {news.text}
            </Link>
            <button type="button" className="text-btn" onClick={() => setNews(null)}>
              Đóng
            </button>
          </div>
        )}
      </div>
    </OrdersContext>
  )
}
