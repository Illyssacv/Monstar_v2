export const LOW_STOCK = 10

export const PAYMENT_LABELS = { CASH: 'Tiền mặt', QR: 'Chuyển khoản QR', CARD: 'Thẻ' }

export const ORDER_STATUS = {
  PENDING: { label: 'Chờ xác nhận', tone: 'warn' },
  CONFIRMED: { label: 'Đã xác nhận', tone: 'neutral' },
  SHIPPING: { label: 'Đang giao', tone: 'neutral' },
  PAID: { label: 'Đã thanh toán', tone: 'ok' },
  CANCELLED: { label: 'Đã hủy', tone: 'danger' },
}

/** Đơn online chưa xong, đang giữ hàng trong kho. */
export const isOpen = (status) => ['PENDING', 'CONFIRMED', 'SHIPPING'].includes(status)

export const EMPLOYEE_STATUS = {
  ACTIVE: { label: 'Đang làm', tone: 'ok' },
  INACTIVE: { label: 'Đã khóa', tone: 'danger' },
}

export const INVENTORY_LABELS = {
  IMPORT: 'Nhập kho',
  EXPORT: 'Xuất kho',
  ADJUST: 'Điều chỉnh',
  SALE: 'Bán hàng',
}
