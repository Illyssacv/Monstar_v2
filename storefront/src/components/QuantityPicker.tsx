import { useState } from 'react'
import { Minus, Plus, Trash2 } from 'lucide-react'
import { useShop } from '../lib/shop'
import type { Product } from '../lib/types'

/**
 * Nút thêm vào giỏ, bấm xong thành bộ tăng giảm số lượng.
 * `large`: nút có chữ cho trang sản phẩm, còn trên thẻ sản phẩm là nút tròn "+".
 */
export function QuantityPicker({ product, large }: { product: Product; large?: boolean }) {
  const { cart, setQuantity } = useShop()
  const quantity = cart.find((l) => l.product.id === product.id)?.quantity ?? 0
  const [added, setAdded] = useState(false) // nút "+" vừa bấm biến mất, nên chuyển focus sang bộ tăng giảm
  const change = (delta: number) => setQuantity(product.id, quantity + delta)

  function add() {
    setAdded(true)
    change(1)
  }

  if (quantity === 0) {
    if (product.available === 0) return <span className="sold-out">Hết hàng</span>
    const label = `Thêm ${product.name} vào giỏ`
    return large ? (
      <button type="button" className="btn btn-main btn-large" aria-label={label} onClick={add}>
        Thêm vào giỏ
      </button>
    ) : (
      <button type="button" className="add" aria-label={label} onClick={add}>
        <Plus size={18} strokeWidth={2.6} aria-hidden="true" />
      </button>
    )
  }

  return (
    <div className={`picker ${large ? 'picker-large' : ''}`} role="group" aria-label={`Số lượng ${product.name}`}>
      <button type="button" aria-label={quantity === 1 ? 'Bỏ khỏi giỏ' : 'Giảm'} onClick={() => change(-1)}>
        {quantity === 1 ? <Trash2 size={15} /> : <Minus size={15} />}
      </button>
      <output>{quantity}</output>
      <button type="button" aria-label="Tăng" autoFocus={added} disabled={quantity >= product.available} onClick={() => change(1)}>
        <Plus size={15} />
      </button>
    </div>
  )
}
