import { useState } from 'react'
import { imageSrc } from '../lib/api'
import type { Product } from '../lib/types'
import { ProductArt } from './ProductArt'

/** Ảnh sản phẩm kèm nhãn; chưa có hoặc hỏng ảnh thì hiện hình minh họa. */
interface Props {
  product: Product
  badge?: boolean
  /** Ảnh thứ mấy, mặc định là ảnh chính. */
  index?: number
}

export function ProductImage({ product, badge, index = 0 }: Props) {
  const [broken, setBroken] = useState<string | null>(null)
  const url = product.images[index]
  const image = url && url !== broken ? url : null

  return (
    <div className="media">
      {image ? (
        <img src={imageSrc(image)} alt="" loading="lazy" onError={() => setBroken(image)} />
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
