import { createContext, useContext } from 'react'

export const ShopContext = createContext(null)

/**
 * { products, categories, error, reload,
 *   cart: [{ product, quantity }], count, total, setQuantity(id, n), clearCart(),
 *   shipping: phí giao của giỏ hiện tại, freeFrom: mức tiền hàng được miễn phí (null nếu không có),
 *   payable: total + shipping,
 *   gone: số món trong giỏ đã ngừng bán, dropGone() }
 */
export const useShop = () => useContext(ShopContext)

export const PAYMENTS = { CASH: 'Tiền mặt khi nhận hàng', QR: 'Chuyển khoản khi nhận hàng' }
