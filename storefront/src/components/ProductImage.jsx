import { useState } from 'react'
import { Bone, Cat, Dog, Droplets, Fish } from 'lucide-react'
import { fold } from '../lib/format'
import { Paw } from './Paw'

const ICONS = [
  [/cho cho|\bcun\b/, Dog],
  [/meo/, Cat],
  [/phu kien|do choi/, Bone],
  [/ve sinh|tam/, Droplets],
  [/\bca\b/, Fish],
]

export function CategoryIcon({ name, size }) {
  const key = fold(name)
  const Icon = ICONS.find(([pattern]) => pattern.test(key))?.[1] ?? Paw
  return <Icon size={size} aria-hidden="true" />
}

/** Ảnh sản phẩm; chưa có hoặc hỏng ảnh thì hiện biểu tượng của danh mục. */
export function ProductImage({ product, iconSize = 64 }) {
  const [broken, setBroken] = useState(null)
  const showImage = product.imageUrl && broken !== product.imageUrl

  return (
    <div className={`photo tint-${product.categoryId % 5}`}>
      {showImage ? (
        <img src={product.imageUrl} alt="" loading="lazy" onError={() => setBroken(product.imageUrl)} />
      ) : (
        <CategoryIcon name={product.categoryName} size={iconSize} />
      )}
    </div>
  )
}
