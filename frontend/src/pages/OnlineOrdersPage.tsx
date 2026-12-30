import { useState } from 'react'
import { api, errorMessage, qs } from '../api/client'
import type { CarrierInfo, OnlineOrder, OnlineOrderDetail, OrderStatus, PaymentQr, Shipment, ShopInfo } from '../api/types'
import { useApi } from '../api/useApi'
import { CancelOrderDialog } from '../components/CancelOrderDialog'
import { KeyedTable } from '../components/DataTable'
import { ShipmentDialog, ZaloDialog } from '../components/DeliveryDialogs'
import { DeliveryProgress } from '../components/DeliveryProgress'
import { useFeedback } from '../components/FeedbackContext'
import { PrintReceipt } from '../components/PrintReceipt'
import { QrDialog } from '../components/QrDialog'
import { Badge, Card, LoadError, PageHeader } from '../components/ui'
import { dateTime, money } from '../lib/format'
import { isOpen, ORDER_STATUS, PAYMENT_LABELS } from '../lib/labels'
import { deliveryReceipt, type Receipt } from '../lib/receipt'

interface Step {
  status: OrderStatus
  action: string
  done?: string
}

/** Bước kế tiếp của mỗi trạng thái: nút chính trên đơn. */
const NEXT_STEP: Partial<Record<OrderStatus, Step>> = {
  PENDING: { status: 'CONFIRMED', action: 'Xác nhận đơn', done: 'Đã xác nhận đơn' },
  CONFIRMED: { status: 'SHIPPING', action: 'Bắt đầu giao' }, // hỏi người giao trước, xem saveShipment
  SHIPPING: { status: 'PAID', action: 'Đã giao, đã thu tiền', done: 'Đã hoàn tất đơn' },
}

/** Đơn khách đặt trên web (storefront/): gọi xác nhận → giao hàng → thu tiền, hoặc hủy kèm lý do (Cashier+). */
export default function OnlineOrdersPage() {
  const feedback = useFeedback()
  const [status, setStatus] = useState('OPEN')
  const [selectedId, setSelectedId] = useState<number | null>(null)
  const [busy, setBusy] = useState(false)
  const [dialog, setDialog] = useState<'cancel' | 'start' | 'shipment' | 'zalo' | null>(null)

  const orders = useApi<OnlineOrder[]>('/online-orders' + qs({ status }), { live: ['orders'] })
  const selected = orders.data?.find((o) => o.orderId === selectedId)
  const detail = useApi<OnlineOrderDetail>(selected ? `/online-orders/${selectedId}` : null, { live: ['orders'] })
  const order = detail.data?.orderId === selectedId ? detail.data : null // có thêm items, updates

  const { reload } = orders
  const shop = useApi<ShopInfo>('/shop-info').data
  const [qr, setQr] = useState<PaymentQr | null>(null)
  const [receipt, setReceipt] = useState<Receipt | null>(null)
  const needsTransfer = Boolean(order && shop?.qrEnabled && order.paymentMethod === 'QR' && isOpen(order.status))

  async function moveTo(order: OnlineOrder, step: Step) {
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
      feedback.error(errorMessage(err))
    }
    setBusy(false)
    reload()
    detail.reload()
  }

  async function cancel(reason: string) {
    if (!order) return
    await api.put(`/orders/${order.orderId}/status`, { status: 'CANCELLED', reason })
    feedback.success(`Đã hủy đơn ${order.code} và hoàn kho.`)
    setDialog(null)
    reload()
  }

  async function saveShipment(shipment: Shipment) {
    if (!order) return
    await api.put(`/online-orders/${order.orderId}/shipment`, shipment)
    if (dialog === 'start') await api.put(`/orders/${order.orderId}/status`, { status: 'SHIPPING' })
    feedback.success(dialog === 'start' ? `Đơn đang được giao: ${order.code}` : 'Đã lưu thông tin giao hàng')
    setDialog(null)
    reload()
    detail.reload()
  }

  async function refreshShipment() {
    if (!order?.shipment) return
    try {
      await api.post(`/online-orders/${order.orderId}/shipment/refresh`)
      feedback.success(`Đã lấy trạng thái mới nhất từ ${order.shipment.carrier}`)
      reload()
      detail.reload()
    } catch (err) {
      feedback.error(errorMessage(err))
    }
  }

  async function loadQr() {
    if (!order) return
    try {
      setQr(await api.get<PaymentQr>(`/orders/${order.orderId}/qr`))
    } catch (err) {
      feedback.error(errorMessage(err))
    }
  }

  /** Đơn còn chờ chuyển khoản thì in kèm mã QR để khách quét khi nhận hàng. */
  async function print() {
    if (!order) return
    try {
      const code = needsTransfer ? await api.get<PaymentQr>(`/orders/${order.orderId}/qr`) : undefined
      setReceipt(deliveryReceipt(order, code))
    } catch (err) {
      feedback.error(errorMessage(err))
    }
  }

  async function addUpdate(message: string) {
    if (!order) return false
    try {
      await api.post(`/online-orders/${order.orderId}/updates`, { message })
      detail.reload()
      return true
    } catch (err) {
      feedback.error(errorMessage(err))
      return false
    }
  }

  const carriers = useApi<CarrierInfo[]>('/carriers')
  const canSync = ({ shipment: s }: OnlineOrder) =>
    s?.trackingCode && carriers.data?.some((c) => c.autoSync && c.name.toLowerCase() === s.carrier.toLowerCase())

  const nextStep = selected && NEXT_STEP[selected.status]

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
          <KeyedTable
            rows={orders.data}
            rowKey={(o) => o.orderId}
            loading={orders.loading && !orders.data}
            empty={status === 'OPEN' ? 'Không có đơn nào cần xử lý' : 'Không có đơn online'}
            onRowClick={(o) => {
              setSelectedId(o.orderId)
              setDialog(null)
            }}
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
              {
                header: 'Trạng thái',
                cell: (o) => (
                  <>
                    <Badge of={ORDER_STATUS[o.status]} />
                    {o.status === 'CONFIRMED' && o.packedAt && <div className="muted small">Đã gói xong</div>}
                    {o.attention && isOpen(o.status) && <div className="text-danger small">Cần xử lý</div>}
                  </>
                ),
              },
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
              {selected.status === 'CONFIRMED' && selected.packedAt && <p className="muted small">Gói xong lúc {dateTime(selected.packedAt)}</p>}
              {selected.cancelReason && <p>Lý do hủy: {selected.cancelReason}</p>}
              <div>
                <div className="strong">{selected.recipientName}</div>
                <span className="contact">
                  <a href={`tel:${selected.phone}`}>{selected.phone}</a>
                  <button type="button" className="link" disabled={!order} onClick={() => setDialog('zalo')}>
                    Nhắn Zalo
                  </button>
                </span>
                <div>{selected.address}</div>
              </div>
              {selected.note && <p>Khách ghi chú: {selected.note}</p>}
              {selected.expiresAt && (
                <p className="muted small">Tự hủy lúc {dateTime(selected.expiresAt)} nếu chưa xác nhận.</p>
              )}
              <LoadError of={detail} />
              {order && (
                <DeliveryProgress
                  key={order.orderId}
                  order={order}
                  onEdit={isOpen(order.status) ? () => setDialog('shipment') : undefined}
                  onRefresh={isOpen(order.status) && canSync(order) ? refreshShipment : undefined}
                  onAdd={['CONFIRMED', 'SHIPPING'].includes(order.status) ? addUpdate : undefined}
                />
              )}
              <ul className="order-items">
                {order?.items.map((i) => (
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
                {selected.discount > 0 && (
                  <>
                    <dt>Mã {selected.voucherCode}</dt>
                    <dd>-{money(selected.discount)}</dd>
                  </>
                )}
                <dt>Phí giao hàng</dt>
                <dd>{selected.shippingFee > 0 ? money(selected.shippingFee) : 'Miễn phí'}</dd>
                <dt className="total-big">Thành tiền</dt>
                <dd className="total-big">{money(selected.finalAmount)}</dd>
              </dl>
              <div className="actions">
                <button type="button" className="btn btn-ghost" disabled={!order || !shop} onClick={print}>
                  In phiếu giao hàng
                </button>
                {needsTransfer && (
                  <button type="button" className="btn btn-ghost" onClick={loadQr}>
                    Mã chuyển khoản
                  </button>
                )}
              </div>
              {nextStep && (
                <div className="actions">
                  <button
                    type="button"
                    className="btn btn-primary"
                    disabled={busy || !order}
                    onClick={() => {
                      if (nextStep.status === 'SHIPPING') setDialog('start')
                      else if (order) moveTo(order, nextStep)
                    }}
                  >
                    {nextStep.action}
                  </button>
                  <button
                    type="button"
                    className="btn btn-danger-ghost"
                    disabled={busy || !order}
                    onClick={() => setDialog('cancel')}
                  >
                    Hủy đơn
                  </button>
                </div>
              )}
            </>
          )}
        </Card>
      </div>
      {order && dialog === 'cancel' && (
        <CancelOrderDialog order={order} onCancel={cancel} onClose={() => setDialog(null)} />
      )}
      {order && (dialog === 'start' || dialog === 'shipment') && (
        <ShipmentDialog
          order={order}
          starting={dialog === 'start'}
          onSave={saveShipment}
          onClose={() => setDialog(null)}
        />
      )}
      {qr && <QrDialog qr={qr} onClose={() => setQr(null)} />}
      {receipt && shop && <PrintReceipt receipt={receipt} shop={shop} onDone={() => setReceipt(null)} />}
      {order && dialog === 'zalo' && <ZaloDialog order={order} onClose={() => setDialog(null)} />}
    </>
  )
}
