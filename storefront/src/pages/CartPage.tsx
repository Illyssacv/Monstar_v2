import { Link } from 'react-router'
import { ProductImage } from '../components/ProductImage'
import { QuantityPicker } from '../components/QuantityPicker'
import { Totals } from '../components/Totals'
import { money } from '../lib/format'
import { useShop } from '../lib/shop'

export default function CartPage() {
  const { products, cart, count, total, shipping, freeFrom, payable, error, setQuantity, gone, dropGone } = useShop()
  const short = cart.filter((l) => l.quantity > l.product.available)

  if (!products) return error ? null : <p className="empty">Đang tải giỏ hàng...</p>

  const goneNotice = gone > 0 && (
    <div className="notice" role="status">
      <span>{gone} món trong giỏ đã ngừng bán nên không đặt được nữa.</span>
      <button type="button" className="btn btn-quiet" onClick={dropGone}>
        Bỏ khỏi giỏ
      </button>
    </div>
  )
  if (cart.length === 0) {
    return (
      <div className="empty">
        <title>Giỏ hàng – Mon Staring</title>
        <h1>Giỏ hàng đang trống</h1>
        {goneNotice}
        <Link to="/" className="btn btn-main">
          Chọn sản phẩm
        </Link>
      </div>
    )
  }

  return (
    <>
      <title>Giỏ hàng – Mon Staring</title>
      <h1>Giỏ hàng</h1>
      {goneNotice}
      <div className="two-col">
        <ul className="lines panel">
          {cart.map(({ product: p, quantity }) => (
            <li key={p.id}>
              <ProductImage product={p} />
              <div className="line-info">
                <Link to={`/products/${p.id}`}>{p.name}</Link>
                <span className="muted">
                  {p.originalPrice !== null && (
                    <>
                      <s>{money(p.originalPrice)}</s>{' '}
                    </>
                  )}
                  {money(p.price)}
                  {p.unit && ` / ${p.unit}`}
                </span>
                {quantity > p.available && (
                  <span className="line-short">
                    {p.available === 0 ? 'Đã hết hàng. ' : `Chỉ còn ${p.available}. `}
                    <button type="button" className="text-btn" onClick={() => setQuantity(p.id, p.available)}>
                      {p.available === 0 ? 'Bỏ khỏi giỏ' : `Lấy ${p.available}`}
                    </button>
                  </span>
                )}
              </div>
              <QuantityPicker product={p} />
              <strong className="line-sum">{money(p.price * quantity)}</strong>
            </li>
          ))}
        </ul>
        <aside className="panel summary">
          <h2>{count} sản phẩm</h2>
          <Totals goods={total} shipping={shipping} total={payable} />
          {shipping > 0 && freeFrom !== null && (
            <p className="muted">Mua thêm {money(freeFrom - total)} để được miễn phí giao hàng.</p>
          )}
          {short.length > 0 ? (
            <button type="button" className="btn btn-main btn-large" disabled>
              Có món không đủ hàng
            </button>
          ) : (
            <Link to="/checkout" className="btn btn-main btn-large">
              Đặt hàng
            </Link>
          )}
        </aside>
      </div>
    </>
  )
}
