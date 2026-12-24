import { Link } from 'react-router'
import { ChevronRight } from 'lucide-react'
import { dateTime, money } from '../lib/format'
import { isOpen, isUnseen, ORDER_LABELS, useOrders, type SavedOrder } from '../lib/orders'

export default function OrdersPage() {
  const { orders } = useOrders()
  return (
    <>
      <title>Đơn của tôi – Mon Staring</title>
      <h1>Đơn của tôi</h1>
      {orders.length === 0 ? (
        <div className="empty">
          <p>Chưa có đơn nào đặt trên trình duyệt này.</p>
          <Link to="/" className="btn btn-main">
            Chọn sản phẩm
          </Link>
        </div>
      ) : (
        <>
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
          <p className="muted">Danh sách này chỉ lưu trên trình duyệt bạn đang dùng.</p>
        </>
      )}
    </>
  )
}

function Tag({ order }: { order: SavedOrder }) {
  if (!order.status || order.status === 'REMOVED') return <i />
  const tone = isUnseen(order) ? 'new' : isOpen(order.status) ? 'open' : order.status.toLowerCase()
  return <span className={`tag tag-${tone}`}>{ORDER_LABELS[order.status]}</span>
}
