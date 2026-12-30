import { ChevronRight } from 'lucide-react'
import { Link } from 'react-router'
import { dateTime, money } from '../lib/format'
import { isOpen, isUnseen, ORDER_LABELS, type SavedOrder } from '../lib/orders'

export function OrderList({ orders }: { orders: SavedOrder[] }) {
  return (
    <ul className="orders panel">
      {orders.map((o) => (
        <li key={o.token}>
          <Link to={`/orders/${o.token}`}>
            <span>
              <strong>{o.code}</strong>
              <span className="muted">{dateTime(o.createdAt)}</span>
            </span>
            <Tag order={o} />
            <strong>{money(o.total)}</strong>
            <ChevronRight size={20} aria-hidden="true" />
          </Link>
        </li>
      ))}
    </ul>
  )
}

function Tag({ order }: { order: SavedOrder }) {
  if (!order.status || order.status === 'REMOVED') return <i />
  const tone = isUnseen(order) ? 'new' : isOpen(order.status) ? 'open' : order.status.toLowerCase()
  return <span className={`tag tag-${tone}`}>{ORDER_LABELS[order.status]}</span>
}
