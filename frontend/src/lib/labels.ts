import type { AppointmentStatus, Department, EmployeeStatus, InventoryType, LeaveStatus, OrderStatus, PaymentMethod } from '../api/types'

export interface StatusLabel {
  label: string
  tone: 'ok' | 'warn' | 'neutral' | 'danger'
}

export const PAYMENT_LABELS: Record<PaymentMethod, string> = { CASH: 'Tiền mặt', QR: 'Chuyển khoản QR', CARD: 'Thẻ' }

export const ORDER_STATUS: Record<OrderStatus, StatusLabel> = {
  PENDING: { label: 'Chờ xác nhận', tone: 'warn' },
  CONFIRMED: { label: 'Đã xác nhận', tone: 'neutral' },
  SHIPPING: { label: 'Đang giao', tone: 'neutral' },
  PAID: { label: 'Đã thanh toán', tone: 'ok' },
  CANCELLED: { label: 'Đã hủy', tone: 'danger' },
}

/** Đơn online chưa xong, đang giữ hàng trong kho. */
export const isOpen = (status: OrderStatus) => ['PENDING', 'CONFIRMED', 'SHIPPING'].includes(status)

export const EMPLOYEE_STATUS: Record<EmployeeStatus, StatusLabel> = {
  ACTIVE: { label: 'Đang làm', tone: 'ok' },
  INACTIVE: { label: 'Đã khóa', tone: 'danger' },
}

export const DEPARTMENT_LABELS: Record<Department, string> = {
  SALES: 'Bán hàng',
  ONLINE: 'Đơn online',
  PACKING: 'Đóng gói',
  STOCK: 'Kiểm kho',
  DELIVERY: 'Giao hàng',
  GROOMING: 'Chăm sóc thú cưng',
}

export const DEPARTMENTS = Object.keys(DEPARTMENT_LABELS) as Department[]

export const LEAVE_STATUS: Record<LeaveStatus, StatusLabel> = {
  PENDING: { label: 'Chờ duyệt', tone: 'warn' },
  APPROVED: { label: 'Đã duyệt', tone: 'ok' },
  REJECTED: { label: 'Từ chối', tone: 'danger' },
  CANCELLED: { label: 'Đã rút', tone: 'neutral' },
}

export const INVENTORY_LABELS: Record<InventoryType, string> = {
  IMPORT: 'Nhập kho',
  EXPORT: 'Xuất kho',
  ADJUST: 'Điều chỉnh',
  SALE: 'Bán hàng',
}

export const APPOINTMENT_STATUS: Record<AppointmentStatus, StatusLabel> = {
  PENDING: { label: 'Chờ xác nhận', tone: 'warn' },
  CONFIRMED: { label: 'Đã xác nhận', tone: 'neutral' },
  DOING: { label: 'Đang làm', tone: 'warn' },
  DONE: { label: 'Xong', tone: 'ok' },
  CANCELLED: { label: 'Đã hủy', tone: 'danger' },
}
