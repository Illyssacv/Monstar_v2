import { Fragment, useState, type SubmitEvent } from 'react'
import { Link } from 'react-router'
import { api, errorMessage, qs } from '../api/client'
import type { Order, ShopInfo } from '../api/types'
import { useApi } from '../api/useApi'
import { useAuth } from '../auth/AuthContext'
import { CancelOrderDialog } from '../components/CancelOrderDialog'
import { DataTable } from '../components/DataTable'
import { useFeedback } from '../components/FeedbackContext'
import { PrintReceipt } from '../components/PrintReceipt'
import { ReturnDialog } from '../components/ReturnDialog'
import { Badge, Card, LoadError, PageHeader } from '../components/ui'
import { discountRows } from '../lib/discount'
import type { InputChange } from '../lib/form'
import { dateTime, firstDayOfMonth, money, number, today } from '../lib/format'
import { isOpen, ORDER_STATUS, PAYMENT_LABELS } from '../lib/labels'
import { serviceName } from '../lib/pets'
import { orderReceipt } from '../lib/receipt'
import { canReturn } from '../lib/refund'

/** UC-07 Quản lý hóa đơn (Cashier+ xem & hủy; Manager xóa mềm). */
export default function OrdersPage() {
  const feedback = useFeedback()
  const isManager = useAuth().can('MANAGER')
  const [draft, setDraft] = useState(() => ({ from: firstDayOfMonth(), to: today(), status: '', q: '' }))
  const [filter, setFilter] = useState(draft)
  const [selectedId, setSelectedId] = useState<number | null>(null)
  const [cancelling, setCancelling] = useState<Order | null>(null)
  const [returning, setReturning] = useState<Order | null>(null)
  const [printing, setPrinting] = useState<Order | null>(null)
  const shop = useApi<ShopInfo>('/shop-info').data

  const orders = useApi<Order[]>('/orders' + qs(filter), { live: ['orders'] })
  const detail = useApi<Order>(selectedId ? `/orders/${selectedId}` : null, { live: ['orders'] })
  const order = detail.data?.id === selectedId ? detail.data : null

  const bind = (name: keyof typeof draft) => ({
    value: draft[name],
    onChange: (e: InputChange) => setDraft((d) => ({ ...d, [name]: e.target.value })),
  })

  function applyFilter(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    setFilter(draft)
    orders.reload()
  }

  async function cancel(order: Order) {
    const ok = await feedback.confirm({
      title: 'Hủy hóa đơn',
      message: `Hủy hóa đơn ${order.code}, hoàn lại khách ${money(order.finalAmount - order.refundedAmount)}? Hàng sẽ được hoàn lại kho.`,
      action: 'Hủy hóa đơn',
    })
    if (!ok) return
    try {
      await api.put(`/orders/${order.id}/status`, { status: 'CANCELLED' })
      feedback.success(`Đã hủy hóa đơn ${order.code} và hoàn kho.`)
    } catch (err) {
      feedback.error(errorMessage(err))
    }
    orders.reload()
    detail.reload()
  }

  async function cancelOnline(reason: string) {
    if (!cancelling) return
    await api.put(`/orders/${cancelling.id}/status`, { status: 'CANCELLED', reason })
    feedback.success(`Đã hủy hóa đơn ${cancelling.code} và hoàn kho.`)
    setCancelling(null)
    orders.reload()
    detail.reload()
  }

  async function remove(order: Order) {
    const ok = await feedback.confirm({
      title: 'Xóa hóa đơn',
      message: `Xóa (ẩn) hóa đơn ${order.code}?`,
      action: 'Xóa hóa đơn',
    })
    if (!ok) return
    try {
      await api.delete(`/orders/${order.id}`)
      feedback.success(`Đã xóa hóa đơn ${order.code}`)
      setSelectedId(null)
      orders.reload()
    } catch (err) {
      feedback.error(errorMessage(err))
    }
  }

  return (
    <>
      <PageHeader title="Hóa đơn" />
      <form className="toolbar" onSubmit={applyFilter}>
        <input type="date" aria-label="Từ ngày" required {...bind('from')} />
        <input type="date" aria-label="Đến ngày" required {...bind('to')} />
        <select aria-label="Trạng thái" {...bind('status')}>
          <option value="">Mọi trạng thái</option>
          {Object.entries(ORDER_STATUS).map(([value, { label }]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
        <input
          className="grow"
          type="search"
          aria-label="Tìm hóa đơn"
          placeholder="Mã HĐ, tên/SĐT khách..."
          {...bind('q')}
        />
        <button type="submit" className="btn btn-primary">
          Lọc
        </button>
      </form>

      <LoadError of={orders} />
      <div className="split">
        <div className="grow">
          <DataTable
            rows={orders.data}
            loading={orders.loading}
            empty="Không có hóa đơn"
            onRowClick={(o) => setSelectedId(o.id)}
            rowClass={(o) => (o.id === selectedId ? 'is-selected' : '')}
            columns={[
              {
                header: 'Mã HĐ / Thời gian',
                nowrap: true,
                cell: (o) => (
                  <>
                    <button type="button" className="link" aria-pressed={o.id === selectedId}>
                      {o.code}
                    </button>
                    <div className="muted small">{dateTime(o.createdAt)}</div>
                  </>
                ),
              },
              { header: 'Khách', cell: (o) => o.customerName ?? 'Khách lẻ' },
              { header: 'Thu ngân', cell: (o) => o.employeeName },
              { header: 'Thành tiền', cell: (o) => money(o.finalAmount), numeric: true },
              { header: 'Trạng thái', cell: (o) => (
                  <>
                    <Badge of={ORDER_STATUS[o.status]} />
                    {o.refundedAmount > 0 && <div className="muted small">Có trả hàng</div>}
                  </>
                ),
              },
            ]}
          />
        </div>

        <Card title={order?.code ?? 'Chi tiết hóa đơn'} className="side side-wide">
          <LoadError of={detail} />
          {!order && !detail.error && (
            <p className="empty">
              {selectedId ? 'Đang tải...' : 'Chọn một hóa đơn trong danh sách để xem chi tiết.'}
            </p>
          )}
          {order && (
            <>
              <p className="order-meta">
                <span className="muted">
                  {dateTime(order.createdAt)} · {PAYMENT_LABELS[order.paymentMethod]}
                </span>
                <Badge of={ORDER_STATUS[order.status]} />
              </p>
              {order.note && <p className="muted">Ghi chú: {order.note}</p>}
              <ul className="order-items">
                {order.items?.map((i) => (
                  <li key={i.productId}>
                    <span>
                      {i.productName}
                      {i.returnedQuantity > 0 && <div className="text-danger small">Đã trả {i.returnedQuantity}</div>}
                    </span>
                    <span className="muted">x{i.quantity}</span>
                    <span>{money(i.subtotal)}</span>
                  </li>
                ))}
                {order.services?.map((s, index) => (
                  <li key={`service-${index}`}>
                    <span>{serviceName(s)}</span>
                    <span className="muted">x{s.quantity}</span>
                    <span>{money(s.subtotal)}</span>
                  </li>
                ))}
              </ul>
              <dl className="totals">
                <dt>Tổng</dt>
                <dd>{money(order.totalAmount)}</dd>
                {discountRows(order).map(([label, amount]) => (
                  <Fragment key={label}>
                    <dt>{label}</dt>
                    <dd>-{money(amount)}</dd>
                  </Fragment>
                ))}
                {order.shippingFee > 0 && (
                  <>
                    <dt>Phí giao hàng</dt>
                    <dd>{money(order.shippingFee)}</dd>
                  </>
                )}
                <dt className="total-big">Thành tiền</dt>
                <dd className="total-big">{money(order.finalAmount)}</dd>
                {order.refundedAmount > 0 && (
                  <>
                    <dt>Đã hoàn khách</dt>
                    <dd>-{money(order.refundedAmount)}</dd>
                  </>
                )}
                {order.pointsEarned > 0 && (
                  <>
                    <dt>Điểm khách tích được</dt>
                    <dd>{number(order.pointsEarned)}</dd>
                  </>
                )}
              </dl>
              {order.returns?.map((r) => (
                <p key={r.id} className="small muted">
                  {dateTime(r.createdAt)}, {r.employeeName}: khách trả{' '}
                  {r.items.map((i) => `${i.quantity} × ${i.productName}`).join(', ')}, hoàn {money(r.refundAmount)}{' '}
                  {r.refundMethod === 'CASH' ? 'tiền mặt' : 'chuyển khoản'}
                  {r.reason && ` (${r.reason})`}
                </p>
              ))}
              <div className="actions">
                <button type="button" className="btn btn-ghost" disabled={!shop} onClick={() => setPrinting(order)}>
                  In hóa đơn
                </button>
                {canReturn(order) && (
                  <button type="button" className="btn btn-ghost" onClick={() => setReturning(order)}>
                    Trả hàng
                  </button>
                )}
                {order.status === 'PAID' && (
                  <button
                    type="button"
                    className="btn btn-danger"
                    onClick={() => (order.online ? setCancelling(order) : cancel(order))}
                  >
                    Hủy hóa đơn
                  </button>
                )}
                {isOpen(order.status) && (
                  <Link to="/online-orders" className="btn btn-primary">
                    Xử lý ở Đơn online
                  </Link>
                )}
                {isManager && !isOpen(order.status) && (
                  <button type="button" className="btn btn-ghost" onClick={() => remove(order)}>
                    Xóa (ẩn)
                  </button>
                )}
              </div>
            </>
          )}
        </Card>
      </div>
      {returning && (
        <ReturnDialog
          order={returning}
          onClose={() => setReturning(null)}
          onDone={(refund) => {
            feedback.success(`Đã nhận hàng trả của ${returning.code}, hoàn khách ${money(refund)}`)
            setReturning(null)
            orders.reload()
            detail.reload()
          }}
        />
      )}
      {printing && shop && (
        <PrintReceipt receipt={orderReceipt(printing)} shop={shop} onDone={() => setPrinting(null)} />
      )}
      {cancelling && (
        <CancelOrderDialog order={cancelling} onCancel={cancelOnline} onClose={() => setCancelling(null)} />
      )}
    </>
  )
}
