import { dateTime } from '../lib/format'

const STEPS = [
  ['PENDING', 'Đã đặt'],
  ['CONFIRMED', 'Đã xác nhận'],
  ['SHIPPING', 'Đang giao'],
  ['PAID', 'Hoàn tất'],
]

/** Các bước của đơn. Cửa hàng có thể bỏ qua bước giữa, khi đó bước ấy không có giờ. */
export function OrderProgress({ order }) {
  const current = STEPS.findIndex(([status]) => status === order.status)
  if (current < 0) return null
  const at = Object.fromEntries(order.history.map((h) => [h.status, h.at]))
  return (
    <ol className="progress" aria-label="Tiến độ đơn hàng">
      {STEPS.map(([status, label], i) => (
        <li key={status} className={i <= current ? 'is-done' : ''} aria-current={i === current ? 'step' : undefined}>
          <span>{label}</span>
          {at[status] && <time dateTime={at[status]}>{dateTime(at[status])}</time>}
        </li>
      ))}
    </ol>
  )
}
