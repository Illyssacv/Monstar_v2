import { useCallback, useEffect, useMemo, useState } from 'react'
import { api } from '../lib/api'
import { ShopContext } from '../lib/shop'
import { load, save } from '../lib/storage'

const CART_KEY = 'monstaring.shop.cart'

export function ShopProvider({ children }) {
  const [products, setProducts] = useState(null)
  const [error, setError] = useState(null)
  const [quantities, setQuantities] = useState(() => load(CART_KEY, {})) // { [productId]: số lượng }

  const reload = useCallback(
    () =>
      api.get('/shop/products').then(
        (list) => {
          setProducts(list)
          setError(null)
        },
        (err) => setError(err.message),
      ),
    [],
  )

  useEffect(() => {
    reload()
  }, [reload])

  useEffect(() => {
    save(CART_KEY, quantities)
  }, [quantities])

  const value = useMemo(() => {
    const categories = new Map()
    for (const p of products ?? []) categories.set(p.categoryId, p.categoryName)

    // Giỏ chỉ lưu id và số lượng: giá, tồn kho luôn lấy theo dữ liệu mới nhất
    const cart = (products ?? [])
      .filter((p) => quantities[p.id] > 0)
      .map((p) => ({ product: p, quantity: quantities[p.id] }))

    return {
      products,
      error,
      reload,
      categories: [...categories].map(([id, name]) => ({ id, name })).sort((a, b) => a.id - b.id),
      cart,
      count: cart.reduce((sum, l) => sum + l.quantity, 0),
      total: cart.reduce((sum, l) => sum + l.product.price * l.quantity, 0),
      setQuantity: (id, quantity) => setQuantities((q) => ({ ...q, [id]: quantity })),
      clearCart: () => setQuantities({}),
    }
  }, [products, error, reload, quantities])

  return <ShopContext value={value}>{children}</ShopContext>
}
