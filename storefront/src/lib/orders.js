import { createContext, useContext } from 'react'

export const OrdersContext = createContext(null)

/**
 * Các đơn đặt trên trình duyệt này, mới nhất trước:
 * { orders: [{ token, code, createdAt, total, status, seen }], unseen, remember(order), markSeen(order) }
 * `seen` là trạng thái khách xem lần cuối; khác `status` nghĩa là đơn có thay đổi khách chưa xem.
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

export const isUnseen = (o) => Boolean(o.status && o.seen && o.status !== o.seen)
