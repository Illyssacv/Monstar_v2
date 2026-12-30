import { Link } from 'react-router'
import { money } from '../lib/format'
import type { Product } from '../lib/types'
import { ProductImage } from './ProductImage'
import { QuantityPicker } from './QuantityPicker'
import { Rating } from './Stars'

export function ProductCard({ product: p }: { product: Product }) {
  return (
    <li className={`product ${p.available === 0 ? 'is-out' : ''}`}>
      <ProductImage product={p} badge />
      <div className="product-info">
        <small>
          {p.categoryName} • {p.unit}
        </small>
        <h3>
          <Link to={`/products/${p.id}`}>{p.name}</Link>
        </h3>
        {p.rating !== null && <Rating value={p.rating} count={p.ratingCount} />}
        <div className="product-row">
          <span className="price">
            {p.originalPrice !== null && <s>{money(p.originalPrice)}</s>}
            {money(p.price)}
          </span>
          <QuantityPicker product={p} />
        </div>
      </div>
    </li>
  )
}
