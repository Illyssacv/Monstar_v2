import { useRef, useState } from 'react'
import { api, newRequestId } from '../api/client'
import type { Order } from '../api/types'
import { money, number, trimToNull } from '../lib/format'
import { pointsBackFor, refundFor } from '../lib/refund'
import { FormDialog } from './Dialog'
import { Field } from './ui'

/** Khách trả lại vài món của hóa đơn đã thanh toán. */
export function ReturnDialog({ order, onDone, onClose }: { order: Order; onDone: (refund: number) => void; onClose: () => void }) {
  const [quantities, setQuantities] = useState<Record<number, number>>({})
  const attempt = useRef<{ content: string; requestId: string } | null>(null) // lần gửi chưa rõ kết quả
  const items = (order.items ?? []).filter((i) => i.returnedQuantity < i.quantity)
  const refund = refundFor(order, quantities)

  async function submit(values: { refundMethod: string; reason: string }) {
    const lines = Object.entries(quantities)
      .filter(([, quantity]) => quantity > 0)
      .map(([id, quantity]) => ({ productId: Number(id), quantity }))
    if (lines.length === 0) throw new Error('Nhập số lượng của ít nhất một món khách trả')
    const body = { items: lines, refundMethod: values.refundMethod, reason: trimToNull(values.reason) }
    const content = JSON.stringify(body)
    if (attempt.current?.content !== content) attempt.current = { content, requestId: newRequestId() }
    const saved = await api.post<Order>(`/orders/${order.id}/returns`, { ...body, requestId: attempt.current.requestId })
    onDone(saved.refundedAmount - order.refundedAmount)
  }

  return (
    <FormDialog title={`Trả hàng ${order.code}`} submitLabel="Trả hàng và hoàn tiền" onSubmit={submit} onClose={onClose}>
      <ul className="return-items field-wide">
        {items.map((i) => {
          const left = i.quantity - i.returnedQuantity
          return (
            <li key={i.productId}>
              <label htmlFor={`return-${i.productId}`}>
                {i.productName}
                <span className="muted small">
                  {money(i.unitPrice)} · còn {left} món chưa trả
                </span>
              </label>
              <input
                id={`return-${i.productId}`}
                type="number"
                min={0}
                max={left}
                step={1}
                value={quantities[i.productId] ?? 0}
                onChange={(e) => setQuantities((q) => ({ ...q, [i.productId]: e.target.valueAsNumber || 0 }))}
              />
            </li>
          )
        })}
      </ul>
      <Field label="Hoàn tiền bằng">
        <select name="refundMethod" defaultValue={order.paymentMethod === 'CASH' ? 'CASH' : 'TRANSFER'}>
          <option value="CASH">Tiền mặt</option>
          <option value="TRANSFER">Chuyển khoản</option>
        </select>
      </Field>
      <Field label="Lý do">
        <input name="reason" maxLength={200} />
      </Field>
      <dl className="totals field-wide">
        <dt className="total-big">Hoàn khách</dt>
        <dd className="total-big">{money(refund)}</dd>
        {order.pointsUsed > 0 && (
          <>
            <dt>Trả lại điểm đã đổi</dt>
            <dd>{number(pointsBackFor(order, quantities))} điểm</dd>
          </>
        )}
      </dl>
      <p className="muted small field-wide">
        Hàng được cộng lại vào kho. Món hỏng không bán tiếp được thì xuất kho ở màn hình Kho hàng.
      </p>
    </FormDialog>
  )
}
