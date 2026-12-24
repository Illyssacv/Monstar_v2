import { dateTime } from '../lib/format'
import type { Order, OrderStatus } from '../lib/types'

const STEPS: [OrderStatus, string][] = [
  ['PENDING', 'Đã đặt'],
  ['CONFIRMED', 'Đã xác nhận'],
  ['SHIPPING', 'Đang giao'],
  ['PAID', 'Hoàn tất'],
]

/** Các bước của đơn. Cửa hàng có thể bỏ qua bước giữa, khi đó bước ấy không có giờ. */
export function OrderProgress({ order }: { order: Order }) {
  const current = STEPS.findIndex(([status]) => status === order.status)
  if (current < 0) return null
  const at = new Map(order.history.map((h) => [h.status, h.at]))
  return (
    <ol className="progress" aria-label="Tiến độ đơn hàng">
      {STEPS.map(([status, label], i) => {
        const time = at.get(status)
        return (
          <li key={status} className={i <= current ? 'is-done' : ''} aria-current={i === current ? 'step' : undefined}>
            <span>{label}</span>
            {time && <time dateTime={time}>{dateTime(time)}</time>}
          </li>
        )
      })}
    </ol>
  )
}
