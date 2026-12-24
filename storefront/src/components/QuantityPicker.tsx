import { Minus, Plus, Trash2 } from 'lucide-react'
import { useShop } from '../lib/shop'
import type { Product } from '../lib/types'

/** Nút "Thêm vào giỏ", bấm xong thành bộ tăng giảm số lượng. */
export function QuantityPicker({ product, large }: { product: Product; large?: boolean }) {
  const { cart, setQuantity } = useShop()
  const quantity = cart.find((l) => l.product.id === product.id)?.quantity ?? 0
  const change = (delta: number) => setQuantity(product.id, quantity + delta)

  if (quantity === 0) {
    return (
      <button
        type="button"
        className={`btn btn-add ${large ? 'btn-large' : ''}`}
        disabled={product.available === 0}
        aria-label={product.available === 0 ? undefined : `Thêm ${product.name} vào giỏ`}
        onClick={() => setQuantity(product.id, 1)}
      >
        {product.available === 0 ? 'Hết hàng' : 'Thêm vào giỏ'}
      </button>
    )
  }

  return (
    <div className={`picker ${large ? 'picker-large' : ''}`} role="group" aria-label={`Số lượng ${product.name}`}>
      <button type="button" aria-label={quantity === 1 ? 'Bỏ khỏi giỏ' : 'Giảm'} onClick={() => change(-1)}>
        {quantity === 1 ? <Trash2 size={16} /> : <Minus size={16} />}
      </button>
      <output>{quantity}</output>
      <button type="button" aria-label="Tăng" disabled={quantity >= product.available} onClick={() => change(1)}>
        <Plus size={16} />
      </button>
    </div>
  )
}
