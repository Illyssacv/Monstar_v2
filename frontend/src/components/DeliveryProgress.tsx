import { useState, type SubmitEvent } from 'react'
import type { OnlineOrderDetail } from '../api/types'
import { dateTime } from '../lib/format'
import { Banner } from './ui'

const SUGGESTIONS = [
  'Đã lấy hàng',
  'Đang trên đường giao',
  'Sắp tới nơi, bạn để ý điện thoại nhé',
  'Chưa gặp được bạn, cửa hàng sẽ giao lại',
]

interface Props {
  order: OnlineOrderDetail
  onEdit?: () => void
  /** Trả về false nếu chưa lưu được, để giữ lại chữ đang gõ. */
  onAdd?: (message: string) => Promise<boolean>
  onRefresh?: () => Promise<void>
}

/** Người giao và các mốc tiến độ của đơn. `onAdd(message)`, `onEdit`, `onRefresh` chỉ có khi đơn còn sửa được. */
export function DeliveryProgress({ order, onEdit, onAdd, onRefresh }: Props) {
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)
  const s = order.shipment

  async function submit(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    setBusy(true)
    if (await onAdd?.(message.trim())) setMessage('')
    setBusy(false)
  }

  async function refresh() {
    setBusy(true)
    await onRefresh?.()
    setBusy(false)
  }

  if (!s && !order.updates.length && !onAdd) return null
  return (
    <section className="delivery" aria-label="Tiến độ giao hàng">
      {order.attention && <Banner tone="error">Cần xử lý: {order.attention}</Banner>}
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
          <div className="delivery-actions">
            {onEdit && (
              <button type="button" className="btn btn-ghost btn-small" onClick={onEdit}>
                Sửa
              </button>
            )}
            {onRefresh && (
              <button type="button" className="btn btn-ghost btn-small" disabled={busy} onClick={refresh}>
                Kiểm tra ngay
              </button>
            )}
          </div>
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
