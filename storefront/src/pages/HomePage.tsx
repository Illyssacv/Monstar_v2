import { Link, useSearchParams } from 'react-router'
import { CategoryIcon, ProductImage } from '../components/ProductImage'
import { Paw } from '../components/Paw'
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
        <Paw size={220} />
        <h1>Bé nhà bạn đang cần gì?</h1>
        <div className="cats" role="group" aria-label="Danh mục">
          {categories.map((c) => (
            <button
              key={c.id}
              type="button"
              className="cat"
              aria-pressed={c.id === categoryId}
              onClick={() => pick(c.id === categoryId ? null : c.id)}
            >
              <span className={`cat-icon tint-${c.id % 5}`}>
                <CategoryIcon name={c.name} size={30} />
              </span>
              {c.name}
            </button>
          ))}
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
          <li key={p.id} className="product">
            <Link to={`/products/${p.id}`}>
              <ProductImage product={p} />
              <span className="product-name">{p.name}</span>
            </Link>
            <span className="price">
              {money(p.price)}
              {p.unit && <small> / {p.unit}</small>}
            </span>
            <QuantityPicker product={p} />
          </li>
        ))}
      </ul>
    </>
  )
}
