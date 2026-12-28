import { useRef, useState, type SubmitEvent } from 'react'
import { Link, Navigate, useNavigate } from 'react-router'
import { api, ApiError, errorMessage } from '../lib/api'
import { Totals } from '../components/Totals'
import { VoucherBox } from '../components/VoucherBox'
import { money } from '../lib/format'
import { useOrders } from '../lib/orders'
import { PAYMENTS, useShop, voucherDiscount } from '../lib/shop'
import { newTrackingToken } from '../lib/token'
import type { Order, Voucher } from '../lib/types'

export default function CheckoutPage() {
  const { products, cart, total, shipping, payable: fullPrice, error: loadError, clearCart, reload } = useShop()
  const { remember } = useOrders()
  const navigate = useNavigate()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<{ message: string; changed: boolean } | null>(null)
  const [voucher, setVoucher] = useState<Voucher | null>(null)
  const discount = voucher ? voucherDiscount(voucher, total) : 0
  const payable = fullPrice - discount
  const attempt = useRef<{ content: string; trackingToken: string } | null>(null) // lần gửi chưa rõ kết quả

  if (!products) return loadError ? null : <p className="empty">Đang tải giỏ hàng...</p>
  if (cart.length === 0 && !busy) return <Navigate to="/cart" replace />

  async function submit(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    const form = Object.fromEntries(new FormData(e.currentTarget)) as Record<string, string> & { phone: string }
    setBusy(true)
    setError(null)
    try {
      const body = {
        ...form,
        phone: form.phone.replace(/[\s.-]/g, ''),
        expectedTotal: payable,
        voucherCode: discount > 0 ? voucher?.code : null,
        items: cart.map((l) => ({ productId: l.product.id, quantity: l.quantity })),
      }
      // Mạng rớt rồi bấm gửi lại đúng đơn đó: dùng lại mã cũ để cửa hàng không nhận hai đơn
      const content = JSON.stringify(body)
      if (attempt.current?.content !== content) attempt.current = { content, trackingToken: newTrackingToken() }
      const order = await api.post<Order>('/shop/orders', { ...body, trackingToken: attempt.current.trackingToken })
      remember(order)
      navigate(`/orders/${order.trackingToken}`, { replace: true, state: { justPlaced: true } })
      clearCart()
      reload()
    } catch (err) {
      const changed = err instanceof ApiError && err.status === 409 // giá, tồn kho hoặc khuyến mãi vừa đổi
      setError({ message: errorMessage(err), changed })
      setBusy(false)
      if (changed) reload()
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
          <VoucherBox goods={total} voucher={voucher} onChange={setVoucher} />
          <Totals goods={total} shipping={shipping} total={payable} voucherCode={voucher?.code} discount={discount} />
          {error && (
            <div className="notice notice-error" role="alert">
              <span>
                {error.message}
                {error.changed && (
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
