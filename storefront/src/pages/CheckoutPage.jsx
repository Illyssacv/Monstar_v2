import { useRef, useState } from 'react'
import { Link, Navigate, useNavigate } from 'react-router'
import { api } from '../lib/api'
import { money } from '../lib/format'
import { PAYMENTS, useShop } from '../lib/shop'
import { rememberOrder } from '../lib/storage'
import { newTrackingToken } from '../lib/token'

export default function CheckoutPage() {
  const { products, cart, total, error: loadError, clearCart, reload } = useShop()
  const navigate = useNavigate()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)
  const attempt = useRef(null) // lần gửi chưa rõ kết quả: { content, trackingToken }

  if (!products) return loadError ? null : <p className="empty">Đang tải giỏ hàng...</p>
  if (cart.length === 0 && !busy) return <Navigate to="/cart" replace />

  async function submit(e) {
    e.preventDefault()
    const form = Object.fromEntries(new FormData(e.currentTarget))
    setBusy(true)
    setError(null)
    try {
      const body = {
        ...form,
        phone: form.phone.replace(/[\s.-]/g, ''),
        expectedTotal: total,
        items: cart.map((l) => ({ productId: l.product.id, quantity: l.quantity })),
      }
      // Mạng rớt rồi bấm gửi lại đúng đơn đó: dùng lại mã cũ để cửa hàng không nhận hai đơn
      const content = JSON.stringify(body)
      if (attempt.current?.content !== content) attempt.current = { content, trackingToken: newTrackingToken() }
      const order = await api.post('/shop/orders', { ...body, trackingToken: attempt.current.trackingToken })
      rememberOrder(order)
      navigate(`/orders/${order.trackingToken}`, { replace: true, state: { justPlaced: true } })
      clearCart()
      reload()
    } catch (err) {
      setError(err)
      setBusy(false)
      if (err.status === 409) reload() // giá hoặc tồn kho vừa đổi
    }
  }

  return (
    <>
      <title>Đặt hàng – Mon Staring</title>
      <h1>Đặt hàng</h1>
      <form className="two-col" onSubmit={submit}>
        <div className="panel form">
          <h2>Giao đến</h2>
          <label>
            Họ tên người nhận
            <input name="recipientName" autoComplete="name" maxLength={100} required />
          </label>
          <label>
            Số điện thoại
            <input
              name="phone"
              type="tel"
              autoComplete="tel-national"
              pattern="\s*0([\s.\-]*[0-9]){9,10}\s*"
              title="Số điện thoại bắt đầu bằng 0, gồm 10–11 số"
              required
            />
            <small>Cửa hàng gọi số này để xác nhận đơn.</small>
          </label>
          <label>
            Địa chỉ
            <input name="address" autoComplete="street-address" maxLength={255} required />
          </label>
          <label>
            Ghi chú (không bắt buộc)
            <textarea name="note" rows={3} maxLength={255} />
          </label>
          <fieldset>
            <legend>Thanh toán</legend>
            {Object.entries(PAYMENTS).map(([value, label], i) => (
              <label key={value} className="radio">
                <input type="radio" name="paymentMethod" value={value} defaultChecked={i === 0} />
                {label}
              </label>
            ))}
          </fieldset>
        </div>
        <aside className="panel summary">
          <h2>Đơn của bạn</h2>
          <ul className="mini-lines">
            {cart.map(({ product: p, quantity }) => (
              <li key={p.id}>
                <span>
                  {quantity} × {p.name}
                </span>
                <span>{money(p.price * quantity)}</span>
              </li>
            ))}
          </ul>
          <dl>
            <dt>Tổng cộng</dt>
            <dd className="price price-large">{money(total)}</dd>
          </dl>
          <p className="muted">Chưa gồm phí giao hàng, cửa hàng sẽ báo khi gọi xác nhận.</p>
          {error && (
            <div className="notice notice-error" role="alert">
              <span>
                {error.message}
                {error.status === 409 && (
                  <>
                    {' '}
                    <Link to="/cart">Xem lại giỏ hàng</Link>
                  </>
                )}
              </span>
            </div>
          )}
          <button type="submit" className="btn btn-main btn-large" disabled={busy}>
            {busy ? 'Đang gửi đơn...' : 'Gửi đơn hàng'}
          </button>
        </aside>
      </form>
    </>
  )
}
