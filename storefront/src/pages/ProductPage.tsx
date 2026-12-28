import { Link, useParams } from 'react-router'
import { ArrowLeft } from 'lucide-react'
import { ProductImage } from '../components/ProductImage'
import { QuantityPicker } from '../components/QuantityPicker'
import { money } from '../lib/format'
import { useShop } from '../lib/shop'

const LOW = 5

export default function ProductPage() {
  const { id } = useParams()
  const { products, cart, error } = useShop()
  const product = products?.find((p) => p.id === Number(id))

  if (!product) {
    if (!products) return error ? null : <p className="empty">Đang tải sản phẩm...</p>
    return (
      <div className="empty">
        <p>Sản phẩm này không còn bán.</p>
        <Link to="/" className="btn btn-main">
          Xem sản phẩm khác
        </Link>
      </div>
    )
  }

  const inCart = cart.some((l) => l.product.id === product.id)
  return (
    <>
      <title>{`${product.name} – Mon Staring`}</title>
      <Link to={`/?category=${product.categoryId}`} className="back">
        <ArrowLeft size={18} aria-hidden="true" />
        {product.categoryName}
      </Link>
      <article className="detail">
        <ProductImage product={product} badge />
        <div className="detail-info">
          <h1>{product.name}</h1>
          <p className="price price-large">
            {product.originalPrice !== null && <s>{money(product.originalPrice)}</s>}
            {money(product.price)}
            {product.unit && <small> / {product.unit}</small>}
          </p>
          {product.available > 0 && product.available <= LOW && (
            <p className="low">
              Chỉ còn {product.available} {product.unit}
            </p>
          )}
          {product.description && <p className="detail-desc">{product.description}</p>}
          <div className="detail-actions">
            <QuantityPicker product={product} large />
            {inCart && (
              <Link to="/cart" className="btn btn-main btn-large">
                Xem giỏ hàng
              </Link>
            )}
          </div>
        </div>
      </article>
    </>
  )
}
