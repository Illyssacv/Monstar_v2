import { Link, useSearchParams } from 'react-router'
import { HeroCat } from '../components/HeroCat'
import { ProductImage } from '../components/ProductImage'
import { QuantityPicker } from '../components/QuantityPicker'
import { fold, money } from '../lib/format'
import { useShop } from '../lib/shop'

export default function HomePage() {
  const { products, categories, error } = useShop()
  const [params, setParams] = useSearchParams()
  const q = params.get('q') ?? ''
  const categoryId = Number(params.get('category')) || null

  const words = fold(q).split(/\s+/).filter(Boolean)
  const found = products
    ?.filter((p) => !categoryId || p.categoryId === categoryId)
    .filter((p) => {
      const text = fold(`${p.name} ${p.categoryName}`)
      return words.every((w) => text.includes(w))
    })
    // Hàng còn bán lên trước, giữ thứ tự tên của API
    .sort((a, b) => Number(b.available > 0) - Number(a.available > 0))

  function pick(id: number | null) {
    setParams((prev) => {
      const next = new URLSearchParams(prev)
      if (id) next.set('category', String(id))
      else next.delete('category')
      return next
    })
  }

  const heading = categories.find((c) => c.id === categoryId)?.name ?? 'Tất cả sản phẩm'

  return (
    <>
      <title>Mon Staring – Đồ dùng cho thú cưng</title>
      <section className="hero">
        <HeroCat />
        <div className="hero-text">
          <p>Cửa hàng thú cưng • Giao nhanh</p>
          <h1>Bé nhà bạn đang cần gì?</h1>
          <div className="chips" role="group" aria-label="Danh mục">
            <button type="button" aria-pressed={categoryId === null} onClick={() => pick(null)}>
              Tất cả
            </button>
            {categories.map((c) => (
              <button key={c.id} type="button" aria-pressed={c.id === categoryId} onClick={() => pick(c.id)}>
                {c.name}
              </button>
            ))}
          </div>
        </div>
      </section>

      <div className="list-head">
        <h2>{q ? `${heading}: “${q}”` : heading}</h2>
        {(q || categoryId) && (
          <button type="button" className="btn btn-quiet" onClick={() => setParams({})}>
            Xem tất cả
          </button>
        )}
      </div>

      {!products && !error && <p className="empty">Đang tải sản phẩm...</p>}
      {products && found?.length === 0 && (
        <p className="empty">
          {products.length === 0 ? 'Cửa hàng chưa bày sản phẩm nào.' : 'Chưa tìm thấy món nào. Bạn thử từ khóa ngắn hơn nhé.'}
        </p>
      )}
      <ul className="grid">
        {found?.map((p) => (
          <li key={p.id} className={`product ${p.available === 0 ? 'is-out' : ''}`}>
            <ProductImage product={p} badge />
            <div className="product-info">
              <small>
                {p.categoryName} • {p.unit}
              </small>
              <h3>
                <Link to={`/products/${p.id}`}>{p.name}</Link>
              </h3>
              <div className="product-row">
                <span className="price">
                  {p.originalPrice !== null && <s>{money(p.originalPrice)}</s>}
                  {money(p.price)}
                </span>
                <QuantityPicker product={p} />
              </div>
            </div>
          </li>
        ))}
      </ul>
    </>
  )
}
