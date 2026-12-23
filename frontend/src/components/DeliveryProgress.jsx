import { useState } from 'react'
import { dateTime } from '../lib/format'

const SUGGESTIONS = [
  'Đã lấy hàng',
  'Đang trên đường giao',
  'Sắp tới nơi, bạn để ý điện thoại nhé',
  'Chưa gặp được bạn, cửa hàng sẽ giao lại',
]

/** Người giao và các mốc tiến độ của đơn. `onAdd(message)` / `onEdit` chỉ có khi đơn còn sửa được. */
export function DeliveryProgress({ order, onEdit, onAdd }) {
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)
  const s = order.shipment

  async function submit(e) {
    e.preventDefault()
    setBusy(true)
    if (await onAdd(message.trim())) setMessage('')
    setBusy(false)
  }

  if (!s && !order.updates.length && !onAdd) return null
  return (
    <section className="delivery" aria-label="Tiến độ giao hàng">
      {s && (
        <div className="delivery-carrier">
          <div>
            <div className="strong">{s.carrier}</div>
            {s.phone && <a href={`tel:${s.phone}`}>{s.phone}</a>}
            {s.trackingCode && <div className="small">Mã vận đơn: {s.trackingCode}</div>}
            {s.trackingUrl && (
              <a className="small" href={s.trackingUrl} target="_blank" rel="noreferrer">
                Tra cứu vận đơn
              </a>
            )}
          </div>
          {onEdit && (
            <button type="button" className="btn btn-ghost btn-small" onClick={onEdit}>
              Sửa
            </button>
          )}
        </div>
      )}
      {onAdd && (
        <form className="delivery-add" onSubmit={submit}>
          <input
            aria-label="Cập nhật tiến độ cho khách"
            placeholder="Cập nhật cho khách..."
            list="progress-messages"
            maxLength={200}
            pattern=".*\S.*"
            required
            value={message}
            onChange={(e) => setMessage(e.target.value)}
          />
          <datalist id="progress-messages">
            {SUGGESTIONS.map((m) => (
              <option key={m} value={m} />
            ))}
          </datalist>
          <button type="submit" className="btn btn-ghost" disabled={busy}>
            Thêm
          </button>
        </form>
      )}
      {order.updates.length > 0 && (
        <ul className="delivery-updates">
          {order.updates.map((u) => (
            <li key={u.at + u.message}>
              {u.message}
              <span className="muted small">{dateTime(u.at)}</span>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
