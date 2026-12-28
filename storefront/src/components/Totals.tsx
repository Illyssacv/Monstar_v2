import { money } from '../lib/format'

interface Props {
  goods: number
  shipping: number
  total: number
  voucherCode?: string | null
  discount?: number
}

/** Tiền hàng, giảm giá, phí giao và tổng khách phải trả. */
export function Totals({ goods, shipping, total, voucherCode, discount = 0 }: Props) {
  return (
    <div className="totals">
      <dl>
        <dt>Tiền hàng</dt>
        <dd>{money(goods)}</dd>
      </dl>
      {discount > 0 && (
        <dl>
          <dt>Mã {voucherCode}</dt>
          <dd>-{money(discount)}</dd>
        </dl>
      )}
      <dl>
        <dt>Phí giao hàng</dt>
        <dd>{shipping > 0 ? money(shipping) : 'Miễn phí'}</dd>
      </dl>
      <dl className="order-total">
        <dt>Tổng cộng</dt>
        <dd className="price price-large">{money(total)}</dd>
      </dl>
    </div>
  )
}
