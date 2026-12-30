import { useEffect, useState } from 'react'
import { ArrowLeft } from 'lucide-react'
import { Link, useParams } from 'react-router'
import { ProductCard } from '../components/ProductCard'
import { ProductImage } from '../components/ProductImage'
import { QuantityPicker } from '../components/QuantityPicker'
import { Rating, Stars } from '../components/Stars'
import { api, imageSrc } from '../lib/api'
import { dateTime, money } from '../lib/format'
import { useShop } from '../lib/shop'
import type { Product, Review } from '../lib/types'

const LOW = 5
const RELATED = 4

export default function ProductPage() {
  const { id } = useParams()
  const { products, error } = useShop()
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
  return <ProductView key={product.id} product={product} products={products ?? []} />
}

function ProductView({ product, products }: { product: Product; products: Product[] }) {
  const { cart } = useShop()
  const [image, setImage] = useState(0)
  const [reviews, setReviews] = useState<Review[]>([])
  const [relatedIds, setRelatedIds] = useState<number[]>([])

  const { id } = product
  useEffect(() => {
    // Hai phần phụ: không tải được thì trang vẫn dùng bình thường
    api.get<Review[]>(`/shop/products/${id}/reviews`).then(setReviews, () => undefined)
    api.get<number[]>(`/shop/products/${id}/related`).then(setRelatedIds, () => undefined)
  }, [id])
  useDescription(product.description ?? `${product.name}, ${product.categoryName}. Giá ${money(product.price)} tại Mon Staring, giao tận nơi.`)

  // Hay mua cùng lên trước, chưa đủ thì thêm món cùng danh mục
  const others = products.filter((p) => p.id !== id && p.available > 0)
  const related = [
    ...relatedIds.flatMap((x) => others.find((p) => p.id === x) ?? []),
    ...others.filter((p) => p.categoryId === product.categoryId && !relatedIds.includes(p.id)),
  ].slice(0, RELATED)
  const inCart = cart.some((l) => l.product.id === id)

  return (
    <>
      <title>{`${product.name} – Mon Staring`}</title>
      <link rel="canonical" href={`${window.location.origin}/products/${id}`} />
      <script type="application/ld+json">{structuredData(product)}</script>
      <Link to={`/?category=${product.categoryId}`} className="back">
        <ArrowLeft size={18} aria-hidden="true" />
        {product.categoryName}
      </Link>
      <article className="detail">
        <div className="gallery">
          <ProductImage product={product} index={image} badge />
          {product.images.length > 1 && (
            <div className="thumbs" role="group" aria-label="Các ảnh của sản phẩm">
              {product.images.map((url, i) => (
                <button key={url} type="button" aria-label={`Ảnh ${i + 1}`} aria-pressed={i === image} onClick={() => setImage(i)}>
                  <img src={imageSrc(url)} alt="" loading="lazy" />
                </button>
              ))}
            </div>
          )}
        </div>
        <div className="detail-info">
          <h1>{product.name}</h1>
          {product.rating !== null && (
            <a href="#danh-gia" className="rating-link">
              <Rating value={product.rating} count={product.ratingCount} />
            </a>
          )}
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

      {related.length > 0 && (
        <section>
          <h2 className="row-title">Có thể bạn cần</h2>
          <ul className="grid">
            {related.map((p) => (
              <ProductCard key={p.id} product={p} />
            ))}
          </ul>
        </section>
      )}

      {reviews.length > 0 && (
        <section id="danh-gia" className="review-list">
          <h2 className="row-title">
            Đánh giá <span className="count">{product.ratingCount}</span>
          </h2>
          <ul>
            {reviews.map((r) => (
              <li key={r.id}>
                <div className="review-head">
                  <strong>{r.authorName}</strong>
                  <Stars value={r.rating} />
                  <time dateTime={r.createdAt}>{dateTime(r.createdAt)}</time>
                </div>
                {r.comment && <p>{r.comment}</p>}
              </li>
            ))}
          </ul>
          <p className="muted">Chỉ khách đã mua và nhận hàng mới đánh giá được.</p>
        </section>
      )}
    </>
  )
}

/** Mô tả cho máy tìm kiếm; rời trang thì trả về câu mô tả chung trong index.html. */
function useDescription(text: string) {
  useEffect(() => {
    const meta = document.querySelector<HTMLMetaElement>('meta[name="description"]')
    if (!meta) return
    const before = meta.content
    meta.content = text
    return () => {
      meta.content = before
    }
  }, [text])
}

/** Dữ liệu có cấu trúc để Google hiện giá, còn hàng và số sao. */
const structuredData = (p: Product) =>
  JSON.stringify({
    '@context': 'https://schema.org',
    '@type': 'Product',
    name: p.name,
    description: p.description ?? undefined,
    category: p.categoryName,
    image: p.images.map((url) => new URL(imageSrc(url), window.location.origin).href),
    offers: {
      '@type': 'Offer',
      price: p.price,
      priceCurrency: 'VND',
      availability: `https://schema.org/${p.available > 0 ? 'InStock' : 'OutOfStock'}`,
      url: `${window.location.origin}/products/${p.id}`,
    },
    aggregateRating: p.rating === null ? undefined : { '@type': 'AggregateRating', ratingValue: p.rating, reviewCount: p.ratingCount },
  })
