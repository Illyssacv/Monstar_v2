import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { Link, useLocation } from 'react-router'
import { api, ApiError } from '../lib/api'
import { notify, notifyPermission } from '../lib/notify'
import { useAccount } from '../lib/account'
import { isOpen, isUnseen, loadOrders, markOf, ORDER_LABELS, OrdersContext, saveOrders, type SavedOrder } from '../lib/orders'
import { useAutoRefresh } from '../lib/useAutoRefresh'
import type { Order, OrderStatus } from '../lib/types'

const MAX_SAVED = 100
const MAX_WATCHED = 5

/** Một đơn trong danh sách đơn của tài khoản; `updates` là số mốc tiến độ. */
interface AccountOrder {
  trackingToken: string
  code: string
  status: OrderStatus
  updates: number
  finalAmount: number
  createdAt: string
}

/** Nhớ các đơn đã đặt, theo dõi đơn chưa xong và báo khi cửa hàng đổi trạng thái. */
export function OrdersProvider({ children }: { children: ReactNode }) {
  const { pathname } = useLocation()
  const [orders, setOrders] = useState(loadOrders)
  const [news, setNews] = useState<{ token: string; text: string } | null>(null)

  // Đọc lại từ localStorage trước khi ghi, vì khách có thể mở nhiều tab
  const update = useCallback((change: (list: SavedOrder[]) => SavedOrder[]) => {
    const next = change(loadOrders()).slice(0, MAX_SAVED)
    saveOrders(next)
    setOrders(next)
  }, [])
  const patch = useCallback(
    (token: string, values: Partial<SavedOrder>) => update((list) => list.map((o) => (o.token === token ? { ...o, ...values } : o))),
    [update],
  )

  async function check(saved: SavedOrder) {
    const path = `/orders/${saved.token}`
    if (path === pathname && document.visibilityState === 'visible') return // trang đơn đang mở tự cập nhật
    let order: Order
    try {
      order = await api.get(`/shop${path}`)
    } catch (err) {
      if (err instanceof ApiError && err.status === 404) patch(saved.token, { status: 'REMOVED', mark: null })
      return // lỗi mạng: thử lại lần sau
    }
    const { status } = order
    const mark = markOf(order)
    if (mark === saved.mark) return
    if (!saved.mark) return patch(saved.token, { status, mark, seen: mark }) // đơn lưu từ bản web cũ
    patch(saved.token, { status, mark })
    const text = `Đơn ${saved.code}: ${(status === saved.status && order.updates[0]?.message) || ORDER_LABELS[status]}`
    setNews({ token: saved.token, text })
    notify('Mon Staring', text, path)
  }

  // Đã đăng nhập thì danh sách theo tài khoản. Đơn chưa xong giữ nguyên bản đang có, để check() còn thấy thay đổi mà báo.
  const accountId = useAccount().account?.id
  const sync = useCallback(() => {
    api.get<AccountOrder[]>('/shop/account/orders').then(
      (list) =>
        update((saved) =>
          list.map((o) => {
            const old = saved.find((x) => x.token === o.trackingToken)
            const mark = `${o.status}:${o.updates}`
            if (old?.status && isOpen(old.status)) return old
            return { token: o.trackingToken, code: o.code, createdAt: o.createdAt, total: o.finalAmount, status: o.status, mark, seen: old?.seen ?? mark }
          }),
        ),
      () => undefined, // lỗi mạng: giữ danh sách đang có
    )
  }, [update])
  useEffect(() => {
    if (accountId) sync()
  }, [accountId, sync])
  useAutoRefresh(sync, accountId ? 60 : 0)

  const watched = orders.filter((o) => !o.status || isOpen(o.status)).slice(0, MAX_WATCHED)
  useAutoRefresh(() => watched.forEach(check), watched.length ? 30 : 0, notifyPermission() === 'granted')

  const value = useMemo(
    () => ({
      orders,
      unseen: orders.filter(isUnseen).length,
      remember: (o: Order) =>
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
      markSeen: (o: Order) => patch(o.trackingToken, { status: o.status, mark: markOf(o), seen: markOf(o) }),
      forget: () => update(() => []),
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
