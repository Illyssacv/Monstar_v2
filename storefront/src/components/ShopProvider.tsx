import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { api, errorMessage } from '../lib/api'
import { ShopContext } from '../lib/shop'
import { load, save } from '../lib/storage'
import { useAutoRefresh } from '../lib/useAutoRefresh'
import type { Product, ShippingPolicy, ShopServices } from '../lib/types'

const CART_KEY = 'monstaring.shop.cart'

export function ShopProvider({ children }: { children: ReactNode }) {
  const [products, setProducts] = useState<Product[] | null>(null)
  const [policy, setPolicy] = useState<ShippingPolicy | null>(null)
  const [petServices, setPetServices] = useState<ShopServices | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [quantities, setQuantities] = useState(() => load<Record<number, number>>(CART_KEY, {})) // mã sản phẩm → số lượng

  // `quiet`: tải ngầm định kỳ, lỗi thì giữ nguyên dữ liệu đang xem thay vì báo lỗi
  const refresh = useCallback(
    (quiet: boolean) =>
      Promise.all([api.get<Product[]>('/shop/products'), api.get<ShippingPolicy>('/shop/shipping')]).then(
        ([list, shipping]) => {
          setProducts(list)
          setPolicy(shipping)
          setError(null)
        },
        (err: unknown) => {
          if (!quiet) setError(errorMessage(err))
        },
      ),
    [],
  )
  const reload = useCallback(() => void refresh(false), [refresh])

  useEffect(() => {
    reload()
  }, [reload])
  useAutoRefresh(() => refresh(true), 60)
  useEffect(() => {
    // Không tải được thì ẩn chỗ đặt lịch, việc mua hàng vẫn bình thường
    api.get<ShopServices>('/shop/services').then(setPetServices, () => undefined)
  }, [])

  useEffect(() => {
    save(CART_KEY, quantities)
  }, [quantities])

  const value = useMemo(() => {
    const categories = new Map<number, string>()
    for (const p of products ?? []) categories.set(p.categoryId, p.categoryName)

    // Giỏ chỉ lưu id và số lượng: giá, tồn kho luôn lấy theo dữ liệu mới nhất
    const cart = (products ?? [])
      .map((p) => ({ product: p, quantity: quantities[p.id] ?? 0 }))
      .filter((l) => l.quantity > 0)

    const onSale = new Set(products?.map((p) => p.id))
    const gone = products ? Object.entries(quantities).filter(([id, n]) => n > 0 && !onSale.has(Number(id))).map(([id]) => id) : []

    const total = cart.reduce((sum, l) => sum + l.product.price * l.quantity, 0)
    const freeFrom = policy?.freeFrom ?? null
    const shipping = !policy || (freeFrom !== null && total >= freeFrom) ? 0 : policy.fee

    return {
      products,
      petServices,
      error,
      reload,
      categories: [...categories].map(([id, name]) => ({ id, name })).sort((a, b) => a.id - b.id),
      cart,
      count: cart.reduce((sum, l) => sum + l.quantity, 0),
      total,
      shipping,
      fee: policy?.fee ?? null,
      freeFrom,
      payable: total + shipping,
      setQuantity: (id: number, quantity: number) => setQuantities((q) => ({ ...q, [id]: quantity })),
      clearCart: () => setQuantities({}),
      gone: gone.length,
      dropGone: () => setQuantities((q) => Object.fromEntries(Object.entries(q).filter(([id]) => !gone.includes(id)))),
    }
  }, [products, petServices, policy, error, reload, quantities])

  return <ShopContext value={value}>{children}</ShopContext>
}
