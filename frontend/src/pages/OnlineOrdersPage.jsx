import { useState } from 'react'
import { api, qs } from '../api/client'
import { useApi } from '../api/useApi'
import { DataTable } from '../components/DataTable'
import { useFeedback } from '../components/FeedbackContext'
import { Badge, Card, LoadError, PageHeader } from '../components/ui'
import { dateTime, money } from '../lib/format'
import { ORDER_STATUS, PAYMENT_LABELS } from '../lib/labels'

/** Đơn khách đặt trên web (storefront/): gọi xác nhận, giao hàng, rồi hoàn tất hoặc hủy (Cashier+). */
export default function OnlineOrdersPage() {
  const feedback = useFeedback()
  const [status, setStatus] = useState('PENDING')
  const [selectedId, setSelectedId] = useState(null)
  const [busy, setBusy] = useState(false)

  const orders = useApi('/online-orders' + qs({ status }), { live: ['orders'] })
  const selected = orders.data?.find((o) => o.orderId === selectedId)
  const detail = useApi(selected ? `/orders/${selectedId}` : null)
  const items = detail.data?.id === selectedId ? detail.data.items : null

  const { reload } = orders

  async function finish(newStatus, question, done) {
    if (!(await feedback.confirm(question))) return
    setBusy(true)
    try {
      await api.put(`/orders/${selected.orderId}/status`, { status: newStatus })
      feedback.success(done)
    } catch (err) {
      feedback.error(err.message)
    }
    setBusy(false)
    reload()
  }

  const complete = () =>
    finish(
      'PAID',
      {
        title: 'Hoàn tất đơn',
        message: `Đã giao đơn ${selected.code} và thu đủ ${money(selected.finalAmount)}?`,
        action: 'Hoàn tất đơn',
        tone: 'primary',
      },
      `Đã hoàn tất đơn ${selected.code}`,
    )

  const cancel = () =>
    finish(
      'CANCELLED',
      {
        title: 'Hủy đơn',
        message: `Hủy đơn ${selected.code}? Hàng sẽ được hoàn lại kho.`,
        action: 'Hủy đơn',
      },
      `Đã hủy đơn ${selected.code} và hoàn kho.`,
    )

  return (
    <>
      <PageHeader title="Đơn online" />
      <div className="toolbar">
        <select aria-label="Trạng thái" value={status} onChange={(e) => setStatus(e.target.value)}>
          <option value="PENDING">Chờ xử lý</option>
          <option value="PAID">{ORDER_STATUS.PAID.label}</option>
          <option value="CANCELLED">{ORDER_STATUS.CANCELLED.label}</option>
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
            empty={status === 'PENDING' ? 'Không có đơn nào đang chờ' : 'Không có đơn online'}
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
                <div className="strong">{selected.recipientName}</div>
                <a href={`tel:${selected.phone}`}>{selected.phone}</a>
                <div>{selected.address}</div>
              </div>
              {selected.note && <p>Khách ghi chú: {selected.note}</p>}
              {selected.expiresAt && (
                <p className="muted small">Tự hủy lúc {dateTime(selected.expiresAt)} nếu chưa hoàn tất.</p>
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
                <dt className="total-big">Thành tiền</dt>
                <dd className="total-big">{money(selected.finalAmount)}</dd>
              </dl>
              {selected.status === 'PENDING' && (
                <div className="actions">
                  <button type="button" className="btn btn-primary" disabled={busy} onClick={complete}>
                    Đã giao, đã thu tiền
                  </button>
                  <button type="button" className="btn btn-danger-ghost" disabled={busy} onClick={cancel}>
                    Hủy đơn
                  </button>
                </div>
              )}
            </>
          )}
        </Card>
      </div>
    </>
  )
}
