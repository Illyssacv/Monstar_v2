import type { Order } from '../api/types'

/**
 * Số tiền hoàn khi trả thêm `quantities` (mã sản phẩm → số lượng), để thu ngân xem trước. Backend tính lại theo cùng
 * công thức (Order.refundFor trong module shared): giảm giá chia theo giá trị hàng, làm tròn tới 1.000 đ, tính trên
 * tổng số đã trả.
 */
export function refundFor(order: Order, quantities: Record<number, number>) {
  const goods = returnedGoods(order, quantities)
  const paid = order.totalAmount - order.discount
  if (goods === order.totalAmount) return paid - order.refundedAmount
  const share = Math.round((order.discount * goods) / order.totalAmount / 1000) * 1000
  return Math.max(Math.min(goods - share, paid), order.refundedAmount) - order.refundedAmount
}

/** Số điểm đã đổi được trả lại cho khách, theo Order.pointsBackFor trong module shared. */
export function pointsBackFor(order: Order, quantities: Record<number, number>) {
  if (order.totalAmount === 0) return 0
  const back = (goods: number) => Math.floor((order.pointsUsed * goods) / order.totalAmount)
  return back(returnedGoods(order, quantities)) - back(returnedGoods(order, {}))
}

const returnedGoods = (order: Order, quantities: Record<number, number>) =>
  (order.items ?? []).reduce((sum, i) => sum + i.unitPrice * (i.returnedQuantity + (quantities[i.productId] ?? 0)), 0)

export const canReturn = (order: Order) =>
  order.status === 'PAID' && (order.items ?? []).some((i) => i.returnedQuantity < i.quantity)
