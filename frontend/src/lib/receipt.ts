import type { OnlineOrderDetail, Order, OrderItem, PaymentQr } from '../api/types'
import { PAYMENT_LABELS } from './labels'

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

export function orderReceipt(o: Order): Receipt {
  const totals: Receipt['totals'] = [['Tiền hàng', o.totalAmount]]
  if (o.discount > 0) totals.push(['Giảm giá', -o.discount])
  if (o.shippingFee > 0) totals.push(['Phí giao hàng', o.shippingFee])
  if (o.refundedAmount > 0) totals.push(['Đã hoàn trả', -o.refundedAmount])
  const people: Receipt['people'] = [['Thu ngân', o.employeeName]]
  if (o.customerName) people.push(['Khách hàng', o.customerName])
  people.push(['Thanh toán', PAYMENT_LABELS[o.paymentMethod]])
  return {
    title: 'Hóa đơn bán hàng',
    code: o.code,
    createdAt: o.createdAt,
    people,
    items: o.items ?? [],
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
      ['Tiền hàng', o.finalAmount - o.shippingFee],
      ['Phí giao hàng', o.shippingFee],
    ],
    finalLabel: paid ? 'Đã thu' : 'Cần thu',
    finalAmount: o.finalAmount,
    note: o.note,
    qr,
  }
}
