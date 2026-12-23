import { useState } from 'react'
import { api, qs } from '../api/client'
import { useApi } from '../api/useApi'
import { CancelOrderDialog } from '../components/CancelOrderDialog'
import { DataTable } from '../components/DataTable'
import { useFeedback } from '../components/FeedbackContext'
import { Badge, Card, LoadError, PageHeader } from '../components/ui'
import { dateTime, money } from '../lib/format'
import { isOpen, ORDER_STATUS, PAYMENT_LABELS } from '../lib/labels'

/** Bước kế tiếp của mỗi trạng thái: nút chính trên đơn. */
const NEXT_STEP = {
  PENDING: { status: 'CONFIRMED', action: 'Xác nhận đơn', done: 'Đã xác nhận đơn' },
  CONFIRMED: { status: 'SHIPPING', action: 'Bắt đầu giao', done: 'Đơn đang được giao:' },
  SHIPPING: { status: 'PAID', action: 'Đã giao, đã thu tiền', done: 'Đã hoàn tất đơn' },
}

/** Đơn khách đặt trên web (storefront/): gọi xác nhận → giao hàng → thu tiền, hoặc hủy kèm lý do (Cashier+). */
export default function OnlineOrdersPage() {
  const feedback = useFeedback()
  const [status, setStatus] = useState('OPEN')
  const [selectedId, setSelectedId] = useState(null)
  const [busy, setBusy] = useState(false)
  const [cancelling, setCancelling] = useState(null)

  const orders = useApi('/online-orders' + qs({ status }), { live: ['orders'] })
  const selected = orders.data?.find((o) => o.orderId === selectedId)
  const detail = useApi(selected ? `/orders/${selectedId}` : null)
  const items = detail.data?.id === selectedId ? detail.data.items : null

  const { reload } = orders

  async function moveTo(order, step) {
    // Chỉ hỏi lại ở bước thu tiền; các bước trước làm liền tay
    if (step.status === 'PAID') {
      const ok = await feedback.confirm({
        title: 'Hoàn tất đơn',
        message: `Đã giao đơn ${order.code} và thu đủ ${money(order.finalAmount)}?`,
        action: 'Hoàn tất đơn',
        tone: 'primary',
      })
      if (!ok) return
    }
    setBusy(true)
    try {
      await api.put(`/orders/${order.orderId}/status`, { status: step.status })
      feedback.success(`${step.done} ${order.code}`)
    } catch (err) {
      feedback.error(err.message)
    }
    setBusy(false)
    reload()
  }

  async function cancel(reason) {
    await api.put(`/orders/${cancelling.orderId}/status`, { status: 'CANCELLED', reason })
    feedback.success(`Đã hủy đơn ${cancelling.code} và hoàn kho.`)
    setCancelling(null)
    reload()
  }

  const nextStep = NEXT_STEP[selected?.status]

  return (
    <>
      <PageHeader title="Đơn online" />
      <div className="toolbar">
        <select aria-label="Trạng thái" value={status} onChange={(e) => setStatus(e.target.value)}>
          <option value="OPEN">Chưa xong</option>
          {Object.entries(ORDER_STATUS).map(([value, { label }]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
          <option value="">Mọi trạng thái</option>
        </select>
        <button type="button" className="btn btn-ghost" onClick={reload}>
          Tải lại
        </button>
      </div>

      <LoadError of={orders} />
      <div className="split">
        <div className="grow">
          <DataTable
            rows={orders.data}
            rowKey={(o) => o.orderId}
            loading={orders.loading && !orders.data}
            empty={status === 'OPEN' ? 'Không có đơn nào cần xử lý' : 'Không có đơn online'}
            onRowClick={(o) => setSelectedId(o.orderId)}
            rowClass={(o) => (o.orderId === selectedId ? 'is-selected' : '')}
            columns={[
              {
                header: 'Mã đơn / Thời gian',
                nowrap: true,
                cell: (o) => (
                  <>
                    <button type="button" className="link" aria-pressed={o.orderId === selectedId}>
                      {o.code}
                    </button>
                    <div className="muted small">{dateTime(o.createdAt)}</div>
                  </>
                ),
              },
              {
                header: 'Người nhận',
                cell: (o) => (
                  <>
                    {o.recipientName}
                    <div className="muted small">{o.phone}</div>
                  </>
                ),
              },
              { header: 'Thành tiền', cell: (o) => money(o.finalAmount), numeric: true },
              { header: 'Trạng thái', cell: (o) => <Badge of={ORDER_STATUS[o.status]} /> },
            ]}
          />
        </div>

        <Card title={selected?.code ?? 'Chi tiết đơn'} className="side side-wide">
          {!selected && <p className="empty">Chọn một đơn trong danh sách để xem chi tiết.</p>}
          {selected && (
            <>
              <div>
                <Badge of={ORDER_STATUS[selected.status]} />
              </div>
              {selected.cancelReason && <p>Lý do hủy: {selected.cancelReason}</p>}
              <div>
                <div className="strong">{selected.recipientName}</div>
                <a href={`tel:${selected.phone}`}>{selected.phone}</a>
                <div>{selected.address}</div>
              </div>
              {selected.note && <p>Khách ghi chú: {selected.note}</p>}
              {selected.expiresAt && (
                <p className="muted small">Tự hủy lúc {dateTime(selected.expiresAt)} nếu chưa xác nhận.</p>
              )}
              <LoadError of={detail} />
              <ul className="order-items">
                {items?.map((i) => (
                  <li key={i.productId}>
                    <span>{i.productName}</span>
                    <span className="muted">x{i.quantity}</span>
                    <span>{money(i.subtotal)}</span>
                  </li>
                ))}
              </ul>
              <dl className="totals">
                <dt>Thu khi giao</dt>
                <dd>{PAYMENT_LABELS[selected.paymentMethod]}</dd>
                <dt>Phí giao hàng</dt>
                <dd>{selected.shippingFee > 0 ? money(selected.shippingFee) : 'Miễn phí'}</dd>
                <dt className="total-big">Thành tiền</dt>
                <dd className="total-big">{money(selected.finalAmount)}</dd>
              </dl>
              {isOpen(selected.status) && (
                <div className="actions">
                  <button
                    type="button"
                    className="btn btn-primary"
                    disabled={busy}
                    onClick={() => moveTo(selected, nextStep)}
                  >
                    {nextStep.action}
                  </button>
                  <button
                    type="button"
                    className="btn btn-danger-ghost"
                    disabled={busy}
                    onClick={() => setCancelling(selected)}
                  >
                    Hủy đơn
                  </button>
                </div>
              )}
            </>
          )}
        </Card>
      </div>
      {cancelling && <CancelOrderDialog order={cancelling} onCancel={cancel} onClose={() => setCancelling(null)} />}
    </>
  )
}
