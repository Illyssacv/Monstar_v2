import type { OnlineOrderDetail, Order, OrderItem, PaymentQr, ServiceLine } from '../api/types'
import { discountRows } from './discount'
import { number } from './format'
import { PAYMENT_LABELS } from './labels'
import { serviceName } from './pets'

export interface Receipt {
  title: string
  code: string
  createdAt: string
  /** Các dòng nhãn – giá trị dưới mã hóa đơn: thu ngân, khách, địa chỉ... */
  people: [label: string, value: string][]
  items: OrderItem[]
  /** Các dòng tiền phía trên dòng tổng cuối. */
  totals: [label: string, amount: number][]
  finalLabel: string
  finalAmount: number
  note: string | null
  /** Có khi khách còn phải chuyển khoản. */
  qr?: PaymentQr
}

/** Dịch vụ in cùng kiểu với sản phẩm; mã âm để không trùng mã sản phẩm. */
const serviceItem = (s: ServiceLine, index: number): OrderItem => ({
  productId: -1 - index,
  productName: serviceName(s),
  quantity: s.quantity,
  unitPrice: s.unitPrice,
  subtotal: s.subtotal,
  returnedQuantity: 0,
})

export function orderReceipt(o: Order): Receipt {
  const totals: Receipt['totals'] = [[o.services?.length ? 'Tổng' : 'Tiền hàng', o.totalAmount]]
  for (const [label, amount] of discountRows(o)) totals.push([label, -amount])
  if (o.shippingFee > 0) totals.push(['Phí giao hàng', o.shippingFee])
  if (o.refundedAmount > 0) totals.push(['Đã hoàn trả', -o.refundedAmount])
  const people: Receipt['people'] = [['Thu ngân', o.employeeName]]
  if (o.customerName) people.push(['Khách hàng', o.customerName])
  if (o.pointsEarned > 0) people.push(['Điểm tích được', number(o.pointsEarned)])
  people.push(['Thanh toán', PAYMENT_LABELS[o.paymentMethod]])
  return {
    title: 'Hóa đơn bán hàng',
    code: o.code,
    createdAt: o.createdAt,
    people,
    items: [...(o.items ?? []), ...(o.services ?? []).map(serviceItem)],
    totals,
    finalLabel: 'Khách trả',
    finalAmount: o.finalAmount - o.refundedAmount,
    note: o.note,
  }
}

/** Phiếu đi kèm đơn online cho người giao. */
export function deliveryReceipt(o: OnlineOrderDetail, qr?: PaymentQr): Receipt {
  const paid = o.status === 'PAID'
  return {
    title: 'Phiếu giao hàng',
    code: o.code,
    createdAt: o.createdAt,
    people: [
      ['Người nhận', o.recipientName],
      ['SĐT', o.phone],
      ['Địa chỉ', o.address],
      ['Thanh toán', PAYMENT_LABELS[o.paymentMethod]],
    ],
    items: o.items,
    totals: [
      ['Tiền hàng', o.finalAmount - o.shippingFee + o.discount],
      ...(o.discount > 0 ? [[`Mã ${o.voucherCode}`, -o.discount] as [string, number]] : []),
      ['Phí giao hàng', o.shippingFee],
    ],
    finalLabel: paid ? 'Đã thu' : 'Cần thu',
    finalAmount: o.finalAmount,
    note: o.note,
    qr,
  }
}
