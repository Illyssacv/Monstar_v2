import { dateTime } from '../lib/format'
import type { Order } from '../lib/types'

/** Người giao và các mốc dọc đường, mới nhất trước. Không có gì thì không hiện. */
export function DeliveryInfo({ order }: { order: Order }) {
  const { shipment: s, updates } = order
  if (order.status === 'CANCELLED' || (!s && updates.length === 0)) return null
  return (
    <section className="panel delivery">
      <h2>Tiến độ giao hàng</h2>
      {updates.length > 0 ? (
        <ul>
          {updates.map((u) => (
            <li key={u.at + u.message}>
              {u.message}
              <time dateTime={u.at}>{dateTime(u.at)}</time>
            </li>
          ))}
        </ul>
      ) : (
        <p className="muted">Cửa hàng sẽ cập nhật khi đơn được giao.</p>
      )}
      {s && (
        <div className="carrier">
          <strong>{s.carrier}</strong>
          {s.phone && <a href={`tel:${s.phone}`}>{s.phone}</a>}
          {s.trackingCode && <span className="muted">Mã vận đơn: {s.trackingCode}</span>}
          {s.trackingUrl && (
            <a href={s.trackingUrl} target="_blank" rel="noreferrer">
              Tra cứu vận đơn
            </a>
          )}
        </div>
      )}
    </section>
  )
}
