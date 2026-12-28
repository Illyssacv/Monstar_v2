import { useMemo, useRef, useState, type SubmitEvent } from 'react'
import { Link } from 'react-router'
import { Minus, Plus, Printer, X } from 'lucide-react'
import { api, errorMessage, newRequestId, qs } from '../api/client'
import type { CashShift, Customer, LoyaltyPolicy, Order, PaymentQr, Product, ShopInfo, Voucher } from '../api/types'
import { useApi } from '../api/useApi'
import { useFeedback } from '../components/FeedbackContext'
import { PrintReceipt } from '../components/PrintReceipt'
import { QrDialog } from '../components/QrDialog'
import { Banner, Card, Field, LoadError, MoneyInput, PageHeader } from '../components/ui'
import { maxPoints, voucherDiscount } from '../lib/discount'
import type { InputChange } from '../lib/form'
import { money, number, parseMoney, trimToNull } from '../lib/format'
import { PAYMENT_LABELS } from '../lib/labels'
import { orderReceipt } from '../lib/receipt'

interface Line {
  product: Product
  quantity: number
}

const EMPTY_PAYMENT = { customerId: '', voucher: '', points: '', discount: '0', paymentMethod: 'CASH', note: '' }

function voucherHint(voucher: Voucher | null, off: number) {
  if (!voucher) return undefined
  return off > 0 ? `Giảm ${money(off)}` : `Chỉ dùng cho đơn từ ${money(voucher.minOrder)}`
}

/** UC-05 Bán hàng: quét barcode / chọn sản phẩm -> giỏ hàng -> thanh toán. */
export default function PosPage() {
  const feedback = useFeedback()
  const customers = useApi<Customer[]>('/customers', { live: ['orders'] })
  const loyalty = useApi<LoyaltyPolicy>('/customers/loyalty').data
  const shop = useApi<ShopInfo>('/shop-info').data
  const shift = useApi<CashShift | null>('/cash-shifts/current')

  const [keyword, setKeyword] = useState('')
  const [query, setQuery] = useState('')
  const products = useApi<Product[]>('/products' + qs({ q: query }), { live: ['products'] })
  const searchSeq = useRef(0)

  const [lines, setLines] = useState<Line[]>([])
  const [payment, setPayment] = useState(EMPTY_PAYMENT)
  const [checked, setChecked] = useState<Voucher | null>(null) // mã khuyến mãi backend vừa xác nhận dùng được
  const [error, setError] = useState<string | null>(null)
  const [sold, setSold] = useState<Order | null>(null) // hóa đơn vừa thanh toán
  const [printing, setPrinting] = useState(false)
  const [qr, setQr] = useState<PaymentQr | null>(null) // đang chờ khách quét
  const lastQr = useRef<PaymentQr | null>(null) // mã đã cấp nhưng chưa thành hóa đơn
  const [busy, setBusy] = useState(false)
  const attempt = useRef<{ sale: string; requestId: string } | null>(null) // lần thanh toán chưa rõ kết quả

  // Giỏ hàng luôn dùng giá và tồn kho mới nhất đang có
  const cart = useMemo(() => {
    const fresh = new Map(products.data?.map((p) => [p.id, p] as const))
    return lines.map((l) => ({ ...l, product: fresh.get(l.product.id) ?? l.product }))
  }, [lines, products.data])

  async function search(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    const q = keyword.trim()
    // Bôi đen để lần quét kế tiếp ghi đè, kể cả khi request này chưa xong
    e.currentTarget.querySelector<HTMLInputElement>('[name=keyword]')?.select()
    const seq = ++searchSeq.current
    try {
      if (q) {
        const found = await api.get<Product[]>('/products' + qs({ q }))
        // Quét barcode khớp đúng 1 sản phẩm -> cho thẳng vào giỏ, giữ nguyên lưới sản phẩm
        const [match] = found
        if (match && found.length === 1 && match.barcode === q) {
          addToCart(match)
          setKeyword((k) => (k.trim() === q ? '' : k))
          return
        }
      }
      if (seq !== searchSeq.current) return // đã có lần tìm mới hơn
      setQuery(q)
      products.reload()
    } catch (err) {
      feedback.error(errorMessage(err))
    }
  }

  function addToCart(product: Product) {
    setError(null)
    setSold(null)
    if (product.sellableQuantity <= 0) {
      feedback.error(`${product.name} đã hết hàng`)
      return
    }
    setLines((lines) =>
      lines.some((l) => l.product.id === product.id)
        ? lines.map((l) =>
            l.product.id === product.id
              ? { product, quantity: Math.min(l.quantity + 1, product.sellableQuantity) }
              : l,
          )
        : [...lines, { product, quantity: 1 }],
    )
  }

  const changeQuantity = (id: number, delta: number) =>
    setLines((lines) => lines.map((l) => (l.product.id === id ? { ...l, quantity: l.quantity + delta } : l)))
  const removeLine = (id: number) => setLines((lines) => lines.filter((l) => l.product.id !== id))

  const bind = (name: keyof typeof payment) => ({
    value: payment[name],
    onChange: (e: InputChange) => setPayment((p) => ({ ...p, [name]: e.target.value })),
  })

  const total = cart.reduce((sum, l) => sum + l.product.sellingPrice * l.quantity, 0)
  const discount = payment.discount.trim() ? parseMoney(payment.discount) : 0 // NaN khi đang gõ dở
  const voucherCode = payment.voucher.trim().toUpperCase()
  const voucher = checked?.code === voucherCode ? checked : null
  const voucherOff = voucher ? voucherDiscount(voucher, total) : 0
  const customer = customers.data?.find((c) => String(c.id) === payment.customerId)
  const points = Number(payment.points)
  const pointsOff = points * (loyalty?.pointValue ?? 0)
  const pointsMax = loyalty && customer ? maxPoints(loyalty, customer.loyaltyPoints, total - discount - voucherOff) : 0
  const payable = total - discount - voucherOff - pointsOff // NaN khi đang gõ dở
  const discountTooBig = cart.length > 0 && payable < 0

  async function checkVoucher() {
    setError(null)
    try {
      setChecked(await api.get<Voucher>('/vouchers/check' + qs({ code: voucherCode, customerId: payment.customerId })))
    } catch (err) {
      setChecked(null)
      setError(errorMessage(err))
    }
  }

  async function checkout(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    setSold(null)
    // Mã vừa gõ chưa áp dụng: áp dụng rồi dừng để thu ngân báo khách số tiền mới
    if (voucherCode && !voucher) {
      await checkVoucher()
      setBusy(false)
      return
    }
    try {
      if (payment.paymentMethod === 'QR' && shop?.qrEnabled && payable > 0) await showQr(payable)
      else await pay()
    } catch (err) {
      setError(errorMessage(err))
      products.reload()
    }
    setBusy(false)
  }

  /** Khách có thể đã quét mã cũ rồi: cùng số tiền thì hiện lại đúng mã đó thay vì cấp mã mới. */
  async function showQr(amount: number) {
    if (lastQr.current?.amount !== amount) lastQr.current = await api.post<PaymentQr>('/orders/qr', { amount })
    setQr(lastQr.current)
  }

  async function pay(paidBy?: PaymentQr) {
    const body = {
      customerId: payment.customerId ? Number(payment.customerId) : null,
      items: cart.map((l) => ({ productId: l.product.id, quantity: l.quantity })),
      discount,
      paymentMethod: payment.paymentMethod,
      note: trimToNull(payment.note),
      code: paidBy?.code ?? null,
      expectedTotal: paidBy?.amount ?? payable,
      voucherCode: voucherCode || null,
      pointsUsed: points,
    }
    // Mạng rớt rồi bấm lại đúng giỏ đó: gửi cùng mã để backend không bán hai lần
    const sale = JSON.stringify(body)
    if (attempt.current?.sale !== sale) attempt.current = { sale, requestId: newRequestId() }
    try {
      setSold(await api.post<Order>('/orders/checkout', { ...body, requestId: attempt.current.requestId }))
    } finally {
      products.reload()
      customers.reload()
    }
    attempt.current = null
    lastQr.current = null
    setQr(null)
    setLines([])
    setPayment(EMPTY_PAYMENT)
    setChecked(null)
  }

  return (
    <div className="pos">
      <div className="pos-products">
        <PageHeader title="Bán hàng (POS)" />
        {!shift.data && !shift.loading && !shift.error && (
          <Banner>
            <span>Bạn chưa mở ca thu ngân, tiền mặt bán lúc này sẽ không được đối chiếu.</span>
            <Link to="/cash-shift" className="btn btn-ghost btn-small">
              Mở ca
            </Link>
          </Banner>
        )}
        <form className="toolbar" onSubmit={search}>
          <input
            className="grow"
            name="keyword"
            aria-label="Quét barcode hoặc tìm sản phẩm"
            placeholder="Quét barcode hoặc gõ tên sản phẩm rồi nhấn Enter..."
            autoComplete="off"
            autoFocus
            value={keyword}
            onChange={(e) => setKeyword(e.target.value)}
          />
          <button type="submit" className="btn btn-primary">
            Tìm
          </button>
        </form>
        <LoadError of={products} />
        {products.data?.length === 0 && <p className="empty">Không tìm thấy sản phẩm</p>}
        <div className="tiles">
          {products.data?.map((p) => (
            <button
              key={p.id}
              type="button"
              className="tile"
              disabled={p.sellableQuantity <= 0}
              onClick={() => addToCart(p)}
            >
              <span className="strong">{p.name}</span>
              <span className="tile-price">
                {money(p.sellingPrice)}
              </span>
              <span className="muted small">
                {p.sellableQuantity > 0 ? `Còn ${number(p.sellableQuantity)} ${p.unit}` : 'Hết hàng'}
                {p.sellingPrice < p.price && (
                  <>
                    {' · '}
                    <s>{money(p.price)}</s>
                  </>
                )}
              </span>
            </button>
          ))}
        </div>
        {cart.length > 0 && (
          <button
            type="button"
            className="btn btn-primary pos-jump"
            onClick={() => document.querySelector('.pos-cart')?.scrollIntoView({ block: 'start' })}
          >
            <span>Xem giỏ hàng ({number(cart.reduce((sum, l) => sum + l.quantity, 0))})</span>
            <span>{money(total)}</span>
          </button>
        )}
      </div>

      <Card title="Giỏ hàng" className="pos-cart">
        <form className="stack" onSubmit={checkout}>
          {cart.length === 0 ? (
            <p className="empty">Chưa có sản phẩm trong giỏ</p>
          ) : (
            <ul className="cart">
              {cart.map(({ product: p, quantity }) => (
                <li key={p.id}>
                  <div className="cart-name">
                    {p.name}
                    {quantity >= p.sellableQuantity && (
                      <span className={`small ${quantity > p.sellableQuantity ? 'text-danger' : 'muted'}`}>
                        {' '}
                        (chỉ còn {number(p.sellableQuantity)})
                      </span>
                    )}
                  </div>
                  <button
                    type="button"
                    className="icon-btn"
                    aria-label={`Bỏ ${p.name} khỏi giỏ`}
                    onClick={() => removeLine(p.id)}
                  >
                    <X size={16} />
                  </button>
                  <div className="stepper">
                    <button
                      type="button"
                      className="icon-btn"
                      aria-label={`Giảm số lượng ${p.name}`}
                      disabled={quantity <= 1}
                      onClick={() => changeQuantity(p.id, -1)}
                    >
                      <Minus size={14} />
                    </button>
                    <span>{quantity}</span>
                    <button
                      type="button"
                      className="icon-btn"
                      aria-label={`Tăng số lượng ${p.name}`}
                      disabled={quantity >= p.sellableQuantity}
                      onClick={() => changeQuantity(p.id, 1)}
                    >
                      <Plus size={14} />
                    </button>
                  </div>
                  <span className="cart-sub">{money(p.sellingPrice * quantity)}</span>
                </li>
              ))}
            </ul>
          )}

          <hr />
          <LoadError of={customers} />
          <Field
            label="Khách hàng"
            hint={customer && `Hạng ${customer.tier}, có ${number(customer.loyaltyPoints)} điểm`}
          >
            <select
              {...bind('customerId')}
              onChange={(e) => setPayment((p) => ({ ...p, customerId: e.target.value, points: '' }))}
            >
              <option value="">Khách lẻ</option>
              {customers.data?.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.fullName} – {c.phone}
                </option>
              ))}
            </select>
          </Field>
          <fieldset className="field">
            <legend className="field-label">Thanh toán</legend>
            <div className="segmented">
              {Object.entries(PAYMENT_LABELS).map(([value, label]) => (
                <label key={value}>
                  <input
                    type="radio"
                    name="paymentMethod"
                    {...bind('paymentMethod')}
                    value={value}
                    checked={payment.paymentMethod === value}
                  />
                  <span>{label}</span>
                </label>
              ))}
            </div>
          </fieldset>
          <div className="form-grid">
            <Field label="Mã khuyến mãi" hint={voucherHint(voucher, voucherOff)}>
              <span className="input-action">
                <input
                  {...bind('voucher')}
                  className="code-input"
                  autoComplete="off"
                  onKeyDown={(e) => {
                    if (e.key !== 'Enter') return
                    e.preventDefault() // Enter ở ô này là áp dụng mã, không phải thanh toán
                    if (voucherCode) checkVoucher()
                  }}
                />
                {voucherCode && !voucher && (
                  <button type="button" className="link" onClick={checkVoucher}>
                    Áp dụng
                  </button>
                )}
              </span>
            </Field>
            {loyalty && loyalty.pointValue > 0 && (
              <Field
                label="Dùng điểm"
                hint={points > 0 ? `Giảm ${money(pointsOff)}` : `${number(loyalty.redeemStep)} điểm = ${money(loyalty.redeemStep * loyalty.pointValue)}`}
              >
                <span className="input-action">
                  <input
                    {...bind('points')}
                    type="number"
                    min={0}
                    max={pointsMax}
                    step={loyalty.redeemStep}
                    disabled={!customer}
                  />
                  {pointsMax > 0 && points === 0 && (
                    <button
                      type="button"
                      className="link"
                      onClick={() => setPayment((p) => ({ ...p, points: String(pointsMax) }))}
                    >
                      Tối đa
                    </button>
                  )}
                </span>
              </Field>
            )}
            <Field label="Giảm giá (đ)">
              <MoneyInput {...bind('discount')} />
            </Field>
            <Field label="Ghi chú">
              <input {...bind('note')} />
            </Field>
          </div>

          <dl className="totals">
            <dt>Tổng</dt>
            <dd>{money(total)}</dd>
            {voucherOff + pointsOff > 0 && (
              <>
                <dt>Khuyến mãi và điểm</dt>
                <dd>-{money(voucherOff + pointsOff)}</dd>
              </>
            )}
            <dt className="total-big">Khách trả</dt>
            <dd className="total-big">{Number.isNaN(payable) ? '—' : money(Math.max(0, payable))}</dd>
          </dl>
          {discountTooBig && <Banner tone="error">Giảm giá lớn hơn tổng tiền</Banner>}
          {error && <Banner tone="error">{error}</Banner>}
          {sold && (
            <Banner tone="success">
              <span>
                Đã thanh toán hóa đơn {sold.code} – {money(sold.finalAmount)}
                {sold.pointsEarned > 0 && `, khách được ${number(sold.pointsEarned)} điểm`}
              </span>
              <button type="button" className="btn btn-ghost btn-small" disabled={!shop} onClick={() => setPrinting(true)}>
                <Printer size={15} aria-hidden="true" />
                In hóa đơn
              </button>
            </Banner>
          )}
          <button
            type="submit"
            className="btn btn-primary btn-block"
            disabled={busy || cart.length === 0 || discountTooBig}
          >
            {busy ? 'Đang thanh toán...' : 'Thanh toán'}
          </button>
        </form>
      </Card>
      {qr && <QrDialog qr={qr} onPaid={() => pay(qr)} onClose={() => setQr(null)} />}
      {printing && sold && shop && (
        <PrintReceipt receipt={orderReceipt(sold)} shop={shop} onDone={() => setPrinting(false)} />
      )}
    </div>
  )
}
