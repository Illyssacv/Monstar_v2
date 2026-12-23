import { createContext, useContext } from 'react'

export const OrdersContext = createContext(null)

/**
 * Các đơn đặt trên trình duyệt này, mới nhất trước:
 * { orders: [{ token, code, createdAt, total, status, mark, seen }], unseen, remember(order), markSeen(order) }
 * `mark` đổi mỗi khi đơn có trạng thái hoặc mốc tiến độ mới; `seen` là mark khách xem lần cuối.
 */
export const useOrders = () => useContext(OrdersContext)

export const ORDER_LABELS = {
  PENDING: 'Chờ xác nhận',
  CONFIRMED: 'Đã xác nhận',
  SHIPPING: 'Đang giao',
  PAID: 'Hoàn tất',
  CANCELLED: 'Đã hủy',
}

export const isOpen = (status) => ['PENDING', 'CONFIRMED', 'SHIPPING'].includes(status)

export const markOf = (order) => `${order.status}:${order.updates.length}`

export const isUnseen = (o) => Boolean(o.mark && o.seen && o.mark !== o.seen)
