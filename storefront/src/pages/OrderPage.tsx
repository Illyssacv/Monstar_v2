import { useCallback, useEffect, useEffectEvent, useRef, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router'
import { useAccount } from '../lib/account'
import { CircleCheck, CircleX, PackageCheck, PhoneCall, Truck, type LucideIcon } from 'lucide-react'
import { DeliveryInfo } from '../components/DeliveryInfo'
import { OrderProgress } from '../components/OrderProgress'
import { ReviewBox } from '../components/ReviewBox'
import { Totals } from '../components/Totals'
import { api, errorMessage } from '../lib/api'
import { dateTime, money } from '../lib/format'
import { notifyPermission } from '../lib/notify'
import { isOpen, markOf, useOrders } from '../lib/orders'
import { PAYMENTS, useShop } from '../lib/shop'
import { useAutoRefresh } from '../lib/useAutoRefresh'
import type { Order, OrderStatus } from '../lib/types'

interface StatusView {
  icon: LucideIcon
  title: string
  text: (order: Order) => string
}

const STATUS: Record<OrderStatus, StatusView> = {
  PENDING: {
    icon: PhoneCall,
    title: 'Chờ cửa hàng xác nhận',
    text: (o) =>
      `Cửa hàng sẽ gọi số ${o.phone} trước khi giao.` +
      (o.expiresAt ? ` Đơn tự hủy nếu chưa được xác nhận trước ${dateTime(o.expiresAt)}.` : ''),
  },
  CONFIRMED: {
    icon: PackageCheck,
    title: 'Cửa hàng đang chuẩn bị hàng',
    text: () => 'Đơn đã được xác nhận. Muốn đổi hoặc hủy, bạn gọi cửa hàng nhé.',
  },
  SHIPPING: {
    icon: Truck,
    title: 'Đơn đang được giao',
    text: (o) => `Bạn chuẩn bị ${money(o.finalAmount)} khi nhận hàng.`,
  },
  PAID: { icon: CircleCheck, title: 'Đã giao và thanh toán', text: () => 'Cảm ơn bạn đã mua hàng ở Mon Staring.' },
  CANCELLED: { icon: CircleX, title: 'Đơn đã hủy', text: (o) => (o.cancelReason ? `Lý do: ${o.cancelReason}.` : '') },
}

export default function OrderPage() {
  const { token = '' } = useParams()
  return <OrderView key={token} token={token} />
}

function OrderView({ token }: { token: string }) {
  const { reload: reloadProducts, products, cart, setQuantity } = useShop()
  const { account, available } = useAccount()
  const navigate = useNavigate()
  const justPlaced = useLocation().state?.justPlaced
  const { markSeen } = useOrders()
  const [order, setOrder] = useState<Order | null>(null)
  const [permission, setPermission] = useState(notifyPermission)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const dialog = useRef<HTMLDialogElement>(null)

  const path = `/shop/orders/${encodeURIComponent(token)}`
  const load = useCallback(
    () =>
      api.get<Order>(path).then(
        (o) => {
          setOrder(o)
          setError(null)
        },
        (err: unknown) => setError(errorMessage(err)),
      ),
    [path],
  )
  useEffect(() => {
    load()
  }, [load])
  // Chờ cửa hàng xử lý thì tự cập nhật; lỗi mạng thoáng qua thì thử lại ở lần sau
  useAutoRefresh(() => void api.get<Order>(path).then(setOrder, () => undefined), order && isOpen(order.status) ? 15 : 0)

  const see = useEffectEvent(() => {
    if (order) markSeen(order)
  })
  const mark = order && markOf(order)
  useEffect(() => {
    if (mark) see()
  }, [mark])

  async function cancel() {
    dialog.current?.close()
    setBusy(true)
    try {
      setOrder(await api.post<Order>(`${path}/cancel`))
      reloadProducts()
    } catch (err) {
      await load()
      setError(errorMessage(err))
    }
    setBusy(false)
  }

  if (!order) {
    return error ? (
      <div className="empty">
        <p>{error}</p>
        <Link to="/" className="btn btn-main">
          Về trang chủ
        </Link>
      </div>
    ) : (
      <p className="empty">Đang tải đơn hàng...</p>
    )
  }

  // Món còn bán, số lượng không vượt quá số đang có
  const again = order.items.flatMap((i) => {
    const p = products?.find((x) => x.id === i.productId && x.available > 0)
    return p ? [{ id: p.id, quantity: Math.min(i.quantity, p.available) }] : []
  })
  function buyAgain() {
    for (const { id, quantity } of again) setQuantity(id, Math.max(quantity, cart.find((l) => l.product.id === id)?.quantity ?? 0))
    navigate('/cart')
  }

  const { icon: Icon, title, text } = STATUS[order.status]
  return (
    <>
      <title>{`Đơn ${order.code} – Mon Staring`}</title>
      <section className={`status status-${order.status.toLowerCase()}`}>
        <Icon size={36} aria-hidden="true" />
        <div>
          {justPlaced && order.status === 'PENDING' && <p>Đã nhận đơn của bạn!</p>}
          <h1>{title}</h1>
          <p>{text(order)}</p>
        </div>
      </section>
      <OrderProgress order={order} />
      <DeliveryInfo order={order} />
      {order.status === 'PAID' && <ReviewBox order={order} />}
      {error && (
        <div className="notice notice-error" role="alert">
          {error}
        </div>
      )}
      {!account && available && (
        <div className="notice">
          <span>Đăng nhập để xem đơn này trên mọi thiết bị.</span>
          <Link to="/login" state={{ from: `/orders/${token}` }} className="btn btn-quiet">
            Đăng nhập
          </Link>
        </div>
      )}
      {isOpen(order.status) && permission === 'default' && (
        <div className="notice">
          <span>Muốn biết ngay khi đơn được xác nhận hoặc bắt đầu giao?</span>
          <button
            type="button"
            className="btn btn-quiet"
            onClick={async () => setPermission(await Notification.requestPermission())}
          >
            Bật thông báo
          </button>
        </div>
      )}
      {isOpen(order.status) && permission === 'granted' && (
        <p className="muted">Trình duyệt sẽ báo khi đơn thay đổi, miễn là bạn còn mở một tab của cửa hàng.</p>
      )}
      <div className="two-col">
        <div className="panel">
          <h2>Đơn {order.code}</h2>
          <p className="muted">Đặt lúc {dateTime(order.createdAt)}</p>
          <ul className="mini-lines">
            {order.items.map((i) => (
              <li key={i.productId}>
                <span>
                  {i.quantity} × {i.productName}
                </span>
                <span>{money(i.subtotal)}</span>
              </li>
            ))}
          </ul>
          <Totals
            goods={order.finalAmount - order.shippingFee + order.discount}
            voucherCode={order.voucherCode}
            discount={order.discount}
            shipping={order.shippingFee}
            total={order.finalAmount}
          />
          {!isOpen(order.status) && again.length > 0 && (
            <button type="button" className="btn btn-main" onClick={buyAgain}>
              Mua lại{again.length < order.items.length && ` ${again.length} món còn bán`}
            </button>
          )}
        </div>
        <aside className="panel">
          <h2>Giao đến</h2>
          <address>
            <strong>{order.recipientName}</strong>
            <br />
            {order.phone}
            <br />
            {order.address}
          </address>
          {order.note && <p>Ghi chú: {order.note}</p>}
          <p className="muted">{PAYMENTS[order.paymentMethod]}</p>
          {order.status === 'PENDING' && (
            <button
              type="button"
              className="btn btn-quiet btn-danger"
              disabled={busy}
              onClick={() => dialog.current?.showModal()}
            >
              {busy ? 'Đang hủy...' : 'Hủy đơn'}
            </button>
          )}
        </aside>
      </div>
      <p className="muted keep-link">
        Lưu link trang này để xem lại đơn. Ai có link đều xem được, nên chỉ gửi cho người bạn tin tưởng.
      </p>

      <dialog ref={dialog} aria-labelledby="cancel-title">
        <h2 id="cancel-title">Hủy đơn {order.code}?</h2>
        <p>Đơn đã hủy không khôi phục được, muốn mua bạn cần đặt lại.</p>
        <div className="dialog-actions">
          <button type="button" className="btn btn-quiet" onClick={() => dialog.current?.close()}>
            Giữ đơn
          </button>
          <button type="button" className="btn btn-main btn-danger-solid" onClick={cancel}>
            Hủy đơn
          </button>
        </div>
      </dialog>
    </>
  )
}
