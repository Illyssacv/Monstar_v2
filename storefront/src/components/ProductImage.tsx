import { useState } from 'react'
import type { Product } from '../lib/types'
import { ProductArt } from './ProductArt'

/** Ảnh sản phẩm 4:3 kèm nhãn; chưa có hoặc hỏng ảnh thì hiện hình minh họa. */
export function ProductImage({ product, badge }: { product: Product; badge?: boolean }) {
  const [broken, setBroken] = useState<string | null>(null)
  const image = product.imageUrl === broken ? null : product.imageUrl

  return (
    <div className="media">
      {image ? (
        <img src={image} alt="" loading="lazy" onError={() => setBroken(image)} />
      ) : (
        <ProductArt product={product} />
      )}
      {badge && (
        <div className="badges">
          {product.available === 0 && <span className="badge badge-out">Hết hàng</span>}
          {product.available > 0 && product.originalPrice !== null && (
            <span className="badge badge-sale">-{Math.max(1, Math.floor(100 - (product.price * 100) / product.originalPrice))}%</span>
          )}
          {product.available > 0 && product.bestSeller && <span className="badge">Bán chạy</span>}
        </div>
      )}
    </div>
  )
}
