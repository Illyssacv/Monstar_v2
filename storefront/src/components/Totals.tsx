import { money } from '../lib/format'

/** Tiền hàng, phí giao và tổng khách phải trả. */
export function Totals({ goods, shipping, total }: { goods: number; shipping: number; total: number }) {
  return (
    <div className="totals">
      <dl>
        <dt>Tiền hàng</dt>
        <dd>{money(goods)}</dd>
      </dl>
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
