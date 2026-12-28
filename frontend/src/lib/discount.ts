import type { LoyaltyPolicy, Order, Voucher } from '../api/types'
import { money, number } from './format'

/** Số tiền mã giảm cho tiền hàng `goods`, cùng công thức với Voucher.discountFor trong module shared. Backend luôn tính lại. */
export function voucherDiscount(v: Voucher, goods: number) {
  if (goods < v.minOrder) return 0
  if (v.kind === 'AMOUNT') return Math.min(v.value, goods)
  return Math.min(Math.floor((goods * v.value) / 100_000) * 1000, v.maxDiscount ?? Infinity)
}

/** Số điểm nhiều nhất dùng được khi còn phải trả `due`, cùng công thức với LoyaltyPolicy.maxPoints. */
export function maxPoints(policy: LoyaltyPolicy, balance: number, due: number) {
  if (policy.pointValue === 0 || !(due > 0)) return 0
  const points = Math.min(Math.floor(due / policy.pointValue), balance)
  return points - (points % policy.redeemStep)
}

/** Các khoản giảm của một hóa đơn, bỏ khoản bằng 0. */
export function discountRows(o: Order): [label: string, amount: number][] {
  const rows: [string, number][] = [
    [`Mã ${o.voucherCode}`, o.voucherDiscount],
    [`Đổi ${number(o.pointsUsed)} điểm`, o.pointsDiscount],
    ['Giảm giá', o.discount - o.voucherDiscount - o.pointsDiscount],
  ]
  return rows.filter(([, amount]) => amount > 0)
}

/** "Giảm 10%, tối đa 50.000 đ" */
export const voucherLabel = (v: Voucher) =>
  `Giảm ${v.kind === 'PERCENT' ? `${v.value}%` : money(v.value)}${v.maxDiscount ? `, tối đa ${money(v.maxDiscount)}` : ''}`
