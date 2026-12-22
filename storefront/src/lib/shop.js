import { createContext, useContext } from 'react'

export const ShopContext = createContext(null)

/**
 * { products, categories, error, reload,
 *   cart: [{ product, quantity }], count, total, setQuantity(id, n), clearCart() }
 */
export const useShop = () => useContext(ShopContext)

export const PAYMENTS = { CASH: 'Tiền mặt khi nhận hàng', QR: 'Chuyển khoản khi nhận hàng' }
