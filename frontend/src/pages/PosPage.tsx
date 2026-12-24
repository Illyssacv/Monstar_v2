import { useMemo, useRef, useState, type SubmitEvent } from 'react'
import { Minus, Plus, X } from 'lucide-react'
import { api, errorMessage, newRequestId, qs } from '../api/client'
import type { Customer, Order, Product } from '../api/types'
import { useApi } from '../api/useApi'
import { useFeedback } from '../components/FeedbackContext'
import { Banner, Card, Field, LoadError, MoneyInput, PageHeader, type Tone } from '../components/ui'
import type { InputChange } from '../lib/form'
import { money, number, parseMoney, trimToNull } from '../lib/format'
import { PAYMENT_LABELS } from '../lib/labels'

interface Line {
  product: Product
  quantity: number
}

const EMPTY_PAYMENT = { customerId: '', discount: '0', paymentMethod: 'CASH', note: '' }

/** UC-05 Bán hàng: quét barcode / chọn sản phẩm -> giỏ hàng -> thanh toán. */
export default function PosPage() {
  const feedback = useFeedback()
  const customers = useApi<Customer[]>('/customers')

  const [keyword, setKeyword] = useState('')
  const [query, setQuery] = useState('')
  const products = useApi<Product[]>('/products' + qs({ q: query }), { live: ['products'] })
  const searchSeq = useRef(0)

  const [lines, setLines] = useState<Line[]>([])
  const [payment, setPayment] = useState(EMPTY_PAYMENT)
  const [result, setResult] = useState<{ tone: Tone; text: string } | null>(null)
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
    setResult(null)
    if (product.stockQuantity <= 0) {
      feedback.error(`${product.name} đã hết hàng`)
      return
    }
    setLines((lines) =>
      lines.some((l) => l.product.id === product.id)
        ? lines.map((l) =>
            l.product.id === product.id
              ? { product, quantity: Math.min(l.quantity + 1, product.stockQuantity) }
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

  const total = cart.reduce((sum, l) => sum + l.product.price * l.quantity, 0)
  const discount = payment.discount.trim() ? parseMoney(payment.discount) : 0 // NaN khi đang gõ dở
  const discountTooBig = cart.length > 0 && discount > total

  async function checkout(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    setBusy(true)
    setResult(null)
    try {
      const body = {
        customerId: payment.customerId ? Number(payment.customerId) : null,
        items: cart.map((l) => ({ productId: l.product.id, quantity: l.quantity })),
        discount,
        paymentMethod: payment.paymentMethod,
        note: trimToNull(payment.note),
      }
      // Mạng rớt rồi bấm lại đúng giỏ đó: gửi cùng mã để backend không bán hai lần
      const sale = JSON.stringify(body)
      if (attempt.current?.sale !== sale) attempt.current = { sale, requestId: newRequestId() }
      const order = await api.post<Order>('/orders/checkout', { ...body, requestId: attempt.current.requestId })
      attempt.current = null
      setResult({
        tone: 'success',
        text: `Đã thanh toán hóa đơn ${order.code} – ${money(order.finalAmount)}`,
      })
      setLines([])
      setPayment(EMPTY_PAYMENT)
    } catch (err) {
      setResult({ tone: 'error', text: errorMessage(err) })
    } finally {
      setBusy(false)
      products.reload()
    }
  }

  return (
    <div className="pos">
      <div className="pos-products">
        <PageHeader title="Bán hàng (POS)" />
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
              disabled={p.stockQuantity <= 0}
              onClick={() => addToCart(p)}
            >
              <span className="strong">{p.name}</span>
              <span className="tile-price">{money(p.price)}</span>
              <span className="muted small">
                {p.stockQuantity > 0 ? `Còn ${number(p.stockQuantity)} ${p.unit}` : 'Hết hàng'}
              </span>
            </button>
          ))}
        </div>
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
                    {quantity >= p.stockQuantity && (
                      <span className={`small ${quantity > p.stockQuantity ? 'text-danger' : 'muted'}`}>
                        {' '}
                        (chỉ còn {number(p.stockQuantity)})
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
                      disabled={quantity >= p.stockQuantity}
                      onClick={() => changeQuantity(p.id, 1)}
                    >
                      <Plus size={14} />
                    </button>
                  </div>
                  <span className="cart-sub">{money(p.price * quantity)}</span>
                </li>
              ))}
            </ul>
          )}

          <hr />
          <LoadError of={customers} />
          <Field label="Khách hàng">
            <select {...bind('customerId')}>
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
            <Field label="Giảm giá (₫)">
              <MoneyInput {...bind('discount')} />
            </Field>
            <Field label="Ghi chú">
              <input {...bind('note')} />
            </Field>
          </div>

          <dl className="totals">
            <dt>Tổng</dt>
            <dd>{money(total)}</dd>
            <dt className="total-big">Khách trả</dt>
            <dd className="total-big">{Number.isNaN(discount) ? '—' : money(Math.max(0, total - discount))}</dd>
          </dl>
          {discountTooBig && <Banner tone="error">Giảm giá lớn hơn tổng tiền</Banner>}
          {result && <Banner tone={result.tone}>{result.text}</Banner>}
          <button
            type="submit"
            className="btn btn-primary btn-block"
            disabled={busy || cart.length === 0 || discountTooBig}
          >
            {busy ? 'Đang thanh toán...' : 'Thanh toán'}
          </button>
        </form>
      </Card>
    </div>
  )
}
