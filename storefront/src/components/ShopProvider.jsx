import { useCallback, useEffect, useMemo, useState } from 'react'
import { api } from '../lib/api'
import { ShopContext } from '../lib/shop'
import { load, save } from '../lib/storage'
import { useAutoRefresh } from '../lib/useAutoRefresh'

const CART_KEY = 'monstaring.shop.cart'

export function ShopProvider({ children }) {
  const [products, setProducts] = useState(null)
  const [policy, setPolicy] = useState(null) // { fee, freeFrom }
  const [error, setError] = useState(null)
  const [quantities, setQuantities] = useState(() => load(CART_KEY, {})) // { [productId]: số lượng }

  // `quiet`: tải ngầm định kỳ, lỗi thì giữ nguyên dữ liệu đang xem thay vì báo lỗi
  const reload = useCallback(
    (quiet = false) =>
      Promise.all([api.get('/shop/products'), api.get('/shop/shipping')]).then(
        ([list, shipping]) => {
          setProducts(list)
          setPolicy(shipping)
          setError(null)
        },
        (err) => quiet !== true && setError(err.message),
      ),
    [],
  )

  useEffect(() => {
    reload()
  }, [reload])
  useAutoRefresh(() => reload(true), 60)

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

    const onSale = new Set(products?.map((p) => p.id))
    const gone = products ? Object.keys(quantities).filter((id) => quantities[id] > 0 && !onSale.has(Number(id))) : []

    const total = cart.reduce((sum, l) => sum + l.product.price * l.quantity, 0)
    const freeFrom = policy?.freeFrom ?? null
    const shipping = !policy || (freeFrom !== null && total >= freeFrom) ? 0 : policy.fee

    return {
      products,
      error,
      reload,
      categories: [...categories].map(([id, name]) => ({ id, name })).sort((a, b) => a.id - b.id),
      cart,
      count: cart.reduce((sum, l) => sum + l.quantity, 0),
      total,
      shipping,
      freeFrom,
      payable: total + shipping,
      setQuantity: (id, quantity) => setQuantities((q) => ({ ...q, [id]: quantity })),
      clearCart: () => setQuantities({}),
      gone: gone.length,
      dropGone: () => setQuantities((q) => Object.fromEntries(Object.entries(q).filter(([id]) => !gone.includes(id)))),
    }
  }, [products, policy, error, reload, quantities])

  return <ShopContext value={value}>{children}</ShopContext>
}
