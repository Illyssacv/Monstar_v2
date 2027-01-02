import { createContext, useContext } from 'react'
import type { PaymentMethod, Product, ShopServices, Voucher } from './types'

export interface CartLine {
  product: Product
  quantity: number
}

interface Shop {
  /** null khi chưa tải xong. */
  products: Product[] | null
  /** Dịch vụ thú cưng, null khi chưa tải xong hoặc không tải được. */
  petServices: ShopServices | null
  categories: { id: number; name: string }[]
  error: string | null
  reload: () => void
  cart: CartLine[]
  count: number
  total: number
  /** Phí giao của giỏ hiện tại. */
  shipping: number
  /** Phí giao đồng giá của cửa hàng, null khi chưa tải xong. */
  fee: number | null
  /** Mức tiền hàng được miễn phí giao, null nếu không có. */
  freeFrom: number | null
  payable: number
  setQuantity: (id: number, quantity: number) => void
  clearCart: () => void
  /** Số món trong giỏ đã ngừng bán. */
  gone: number
  dropGone: () => void
}

export const ShopContext = createContext<Shop | null>(null)

export function useShop() {
  const shop = useContext(ShopContext)
  if (!shop) throw new Error('useShop phải nằm trong ShopProvider')
  return shop
}

/** Số tiền mã giảm cho tiền hàng `goods`, cùng công thức với Voucher.discountFor trong module shared. Backend luôn tính lại. */
export function voucherDiscount(v: Voucher, goods: number) {
  if (goods < v.minOrder) return 0
  if (v.kind === 'AMOUNT') return Math.min(v.value, goods)
  return Math.min(Math.floor((goods * v.value) / 100_000) * 1000, v.maxDiscount ?? Infinity)
}

export const PAYMENTS: Record<PaymentMethod, string> = { CASH: 'Tiền mặt khi nhận hàng', QR: 'Chuyển khoản khi nhận hàng' }
