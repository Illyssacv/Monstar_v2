export const LOW_STOCK = 10

export const PAYMENT_LABELS = { CASH: 'Tiền mặt', QR: 'Chuyển khoản QR', CARD: 'Thẻ' }

export const ORDER_STATUS = {
  PAID: { label: 'Đã thanh toán', tone: 'ok' },
  PENDING: { label: 'Chờ', tone: 'neutral' },
  CANCELLED: { label: 'Đã hủy', tone: 'danger' },
}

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
