/** Dữ liệu API trả về cho web khách, khớp các record trong shared/src/main/java/com/monstaring/model. Ngày giờ là chuỗi ISO. */

export type OrderStatus = 'PENDING' | 'CONFIRMED' | 'SHIPPING' | 'PAID' | 'CANCELLED'
export type PaymentMethod = 'CASH' | 'QR'

export interface Product {
  id: number
  categoryId: number
  categoryName: string
  name: string
  /** Giá bán lúc này. */
  price: number
  /** Giá gốc, chỉ có khi đang giảm giá. */
  originalPrice: number | null
  available: number
  unit: string
  description: string | null
  /** Ảnh đầu là ảnh chính; trống thì hiện hình minh họa. */
  images: string[]
  /** Bán nhiều nhất trong 30 ngày qua. */
  bestSeller: boolean
  /** Điểm trung bình, null khi chưa có đánh giá. */
  rating: number | null
  ratingCount: number
}

export interface Review {
  id: number
  productId: number
  authorName: string
  rating: number
  comment: string | null
  createdAt: string
}

export interface Voucher {
  code: string
  name: string
  kind: 'PERCENT' | 'AMOUNT'
  value: number
  maxDiscount: number | null
  minOrder: number
}

export interface ShippingPolicy {
  fee: number
  /** Tiền hàng từ mức này thì miễn phí giao, null nếu không có. */
  freeFrom: number | null
}

export interface Shipment {
  carrier: string
  phone: string | null
  trackingCode: string | null
  trackingUrl: string | null
}

export interface Order {
  orderId: number
  trackingToken: string
  code: string
  status: OrderStatus
  recipientName: string
  phone: string
  address: string
  note: string | null
  paymentMethod: PaymentMethod
  voucherCode: string | null
  discount: number
  shippingFee: number
  finalAmount: number
  createdAt: string
  expiresAt: string | null
  cancelReason: string | null
  shipment: Shipment | null
  items: { productId: number; productName: string; quantity: number; returnedQuantity: number | null; unitPrice: number; subtotal: number }[]
  /** Giờ đơn vào từng trạng thái. */
  history: { status: OrderStatus; at: string }[]
  /** Các mốc dọc đường, mới nhất trước. */
  updates: { message: string; at: string }[]
}
