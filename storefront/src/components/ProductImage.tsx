import { useState } from 'react'
import { Bone, Cat, Dog, Droplets, Fish, type LucideIcon } from 'lucide-react'
import { fold } from '../lib/format'
import { Paw } from './Paw'
import type { Product } from '../lib/types'

const ICONS: [RegExp, LucideIcon][] = [
  [/cho cho|\bcun\b/, Dog],
  [/meo/, Cat],
  [/phu kien|do choi/, Bone],
  [/ve sinh|tam/, Droplets],
  [/\bca\b/, Fish],
]

export function CategoryIcon({ name, size }: { name: string; size: number }) {
  const key = fold(name)
  const Icon = ICONS.find(([pattern]) => pattern.test(key))?.[1] ?? Paw
  return <Icon size={size} aria-hidden="true" />
}

/** Ảnh sản phẩm; chưa có hoặc hỏng ảnh thì hiện biểu tượng của danh mục. */
export function ProductImage({ product, iconSize = 64 }: { product: Product; iconSize?: number }) {
  const [broken, setBroken] = useState<string | null>(null)
  const image = product.imageUrl === broken ? null : product.imageUrl

  return (
    <div className={`photo tint-${product.categoryId % 5}`}>
      {image ? (
        <img src={image} alt="" loading="lazy" onError={() => setBroken(image)} />
      ) : (
        <CategoryIcon name={product.categoryName} size={iconSize} />
      )}
    </div>
  )
}
