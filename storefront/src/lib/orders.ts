import { createContext, useContext } from 'react'
import { load, save } from './storage'
import type { Order, OrderStatus } from './types'

/** Đơn đặt trên trình duyệt này, lưu trong localStorage. Đơn lưu từ bản web cũ thiếu các trường không bắt buộc. */
export interface SavedOrder {
  token: string
  code: string
  createdAt: string
  total: number
  /** REMOVED: cửa hàng đã xóa đơn. */
  status?: OrderStatus | 'REMOVED'
  /** Đổi mỗi khi đơn có trạng thái hoặc mốc tiến độ mới. */
  mark?: string | null
  /** `mark` khách xem lần cuối. */
  seen?: string
}

interface Orders {
  /** Mới nhất trước. */
  orders: SavedOrder[]
  unseen: number
  remember: (order: Order) => void
  markSeen: (order: Order) => void
  /** Xóa danh sách trên trình duyệt này, khi khách đăng xuất. */
  forget: () => void
}

const KEY = 'monstaring.shop.orders'

export const loadOrders = () => load<SavedOrder[]>(KEY, [])
export const saveOrders = (orders: SavedOrder[]) => save(KEY, orders)
export const savedTokens = () => loadOrders().map((o) => o.token)

export const OrdersContext = createContext<Orders | null>(null)

export function useOrders() {
  const orders = useContext(OrdersContext)
  if (!orders) throw new Error('useOrders phải nằm trong OrdersProvider')
  return orders
}

export const ORDER_LABELS: Record<OrderStatus, string> = {
  PENDING: 'Chờ xác nhận',
  CONFIRMED: 'Đã xác nhận',
  SHIPPING: 'Đang giao',
  PAID: 'Hoàn tất',
  CANCELLED: 'Đã hủy',
}

export const isOpen = (status: OrderStatus | 'REMOVED') => ['PENDING', 'CONFIRMED', 'SHIPPING'].includes(status)

export const markOf = (order: Order) => `${order.status}:${order.updates.length}`

export const isUnseen = (o: SavedOrder) => Boolean(o.mark && o.seen && o.mark !== o.seen)
