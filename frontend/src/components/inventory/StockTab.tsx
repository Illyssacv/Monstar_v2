import { useState, type SubmitEvent } from 'react'
import { api, errorMessage, qs } from '../../api/client'
import type { Batch, InventoryTransaction, Product } from '../../api/types'
import { useApi } from '../../api/useApi'
import { expiryStatus, isExpired, EXPIRY_DAYS } from '../../lib/expiry'
import type { InputChange } from '../../lib/form'
import { date, dateTime, number, trimToNull } from '../../lib/format'
import { INVENTORY_LABELS } from '../../lib/labels'
import { DataTable } from '../DataTable'
import { useFeedback } from '../FeedbackContext'
import { Badge, Banner, Card, Field, LoadError } from '../ui'

const EMPTY_FORM = { productId: '', batchId: '', type: 'EXPORT', quantity: '1', note: '' }

/** Xuất / kiểm kê, cảnh báo sắp hết hàng và sắp hết hạn, lịch sử kho. */
export function StockTab() {
  const feedback = useFeedback()
  const live = { live: ['products' as const] }
  const products = useApi<Product[]>('/products', live)
  const lowStock = useApi<Product[]>('/products/low-stock', live)
  const expiring = useApi<Batch[]>('/inventory/expiring' + qs({ days: EXPIRY_DAYS }), live)
  const history = useApi<InventoryTransaction[]>('/inventory/transactions', live)

  const [form, setForm] = useState(EMPTY_FORM)
  const batches = useApi<Batch[]>(form.productId ? `/inventory/batches?productId=${form.productId}` : null, live)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const bind = (name: keyof typeof form) => ({
    value: form[name],
    onChange: (e: InputChange) => setForm((f) => ({ ...f, [name]: e.target.value })),
  })

  function reload() {
    products.reload()
    lowStock.reload()
    expiring.reload()
    history.reload()
  }

  async function submit(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      const updated = await api.post<Product>('/inventory/adjust', {
        productId: Number(form.productId),
        batchId: form.batchId ? Number(form.batchId) : null,
        type: form.type,
        quantity: Number(form.quantity),
        note: trimToNull(form.note),
      })
      feedback.success(`${updated.name}: tồn kho mới ${number(updated.stockQuantity)}`)
      setForm((f) => ({ ...f, batchId: '', quantity: '1', note: '' }))
      reload()
      batches.reload()
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  async function discard(b: Batch) {
    const ok = await feedback.confirm({
      title: 'Xuất bỏ hàng hết hạn',
      message: `Xuất bỏ ${number(b.remaining)} ${b.unit} ${b.productName} đã hết hạn ngày ${date(b.expiresOn ?? '')}?`,
      action: 'Xuất bỏ',
    })
    if (!ok) return
    try {
      await api.post('/inventory/adjust', {
        productId: b.productId,
        batchId: b.id,
        type: 'EXPORT',
        quantity: b.remaining,
        note: 'Hết hạn sử dụng',
      })
      feedback.success(`Đã xuất bỏ ${b.productName} hết hạn`)
    } catch (err) {
      feedback.error(errorMessage(err))
    }
    reload()
  }

  return (
    <>
      <LoadError of={products} />
      <div className="split">
        <Card title="Xuất kho, kiểm kê" className="grow">
          <form className="stack" onSubmit={submit}>
            <div className="form-grid">
              <Field label="Sản phẩm *">
                <select
                  value={form.productId}
                  onChange={(e) => setForm((f) => ({ ...f, productId: e.target.value, batchId: '' }))}
                  required
                >
                  <option value="" disabled>
                    -- Chọn sản phẩm --
                  </option>
                  {products.data?.map((p) => (
                    <option key={p.id} value={p.id}>
                      {p.name} (tồn {p.stockQuantity})
                    </option>
                  ))}
                </select>
              </Field>
              <Field label="Lô hàng">
                <select {...bind('batchId')} disabled={!form.productId}>
                  <option value="">{form.type === 'EXPORT' ? 'Tự chọn, lô gần hết hạn trước' : 'Tự chọn'}</option>
                  {batches.data?.map((b) => (
                    <option key={b.id} value={b.id}>
                      {batchName(b)}, còn {number(b.remaining)}
                    </option>
                  ))}
                </select>
              </Field>
              <Field label="Loại phiếu">
                <select {...bind('type')}>
                  <option value="EXPORT">Xuất kho (hỏng, trả NCC) (-)</option>
                  <option value="ADJUST">Điều chỉnh kiểm kê (+/-)</option>
                </select>
              </Field>
              <Field
                label="Số lượng"
                hint={form.type === 'ADJUST' ? 'Nhập số âm nếu kiểm kê thấy thiếu hàng' : undefined}
              >
                <input type="number" step="1" min={form.type === 'ADJUST' ? undefined : 1} required {...bind('quantity')} />
              </Field>
              <Field label="Ghi chú" wide>
                <input maxLength={255} {...bind('note')} />
              </Field>
            </div>
            {error && <Banner tone="error">{error}</Banner>}
            <div>
              <button type="submit" className="btn btn-primary" disabled={busy}>
                {busy ? 'Đang ghi...' : 'Ghi phiếu kho'}
              </button>
            </div>
          </form>
        </Card>

        <div className="side side-stack">
          <Card title="Hạn sử dụng">
            <LoadError of={expiring} />
            {expiring.data && expiring.data.length > 0 && (
              <ul className="low-list expiring">
                {expiring.data.map((b) => {
                  const status = expiryStatus(b)
                  return (
                    <li key={b.id}>
                      <span>
                        {b.productName}
                        <span className="muted small">
                          {' '}
                          {number(b.remaining)} {b.unit}, hạn {date(b.expiresOn ?? '')}
                        </span>
                      </span>
                      {isExpired(b) ? (
                        <button type="button" className="btn btn-danger-ghost btn-small" onClick={() => discard(b)}>
                          Xuất bỏ
                        </button>
                      ) : (
                        status && <Badge of={status} />
                      )}
                    </li>
                  )
                })}
              </ul>
            )}
            {expiring.data?.length === 0 && <p className="empty">Không có hàng hết hạn trong {EXPIRY_DAYS} ngày tới</p>}
          </Card>
          <Card title="Sắp hết hàng">
            <LoadError of={lowStock} />
            {lowStock.data && lowStock.data.length > 0 && (
              <ul className="low-list">
                {lowStock.data.map((p) => (
                  <li key={p.id}>
                    <span>{p.name}</span>
                    <strong>
                      {number(p.sellableQuantity)} {p.unit}
                    </strong>
                  </li>
                ))}
              </ul>
            )}
            {lowStock.data?.length === 0 && <p className="empty">Không có sản phẩm sắp hết hàng</p>}
          </Card>
        </div>
      </div>

      <h2 className="section-title">Lịch sử kho</h2>
      <LoadError of={history} />
      <DataTable
        rows={history.data}
        loading={history.loading}
        empty="Chưa có giao dịch kho"
        columns={[
          { header: 'Thời gian', cell: (t) => dateTime(t.createdAt), nowrap: true },
          { header: 'Sản phẩm', cell: (t) => <span className="strong">{t.productName}</span> },
          { header: 'Loại', cell: (t) => INVENTORY_LABELS[t.type], nowrap: true },
          { header: 'SL', cell: (t) => (t.quantity > 0 ? '+' : '') + number(t.quantity), numeric: true },
          { header: 'Người thực hiện', cell: (t) => t.employeeName },
          { header: 'Ghi chú', cell: (t) => t.note },
        ]}
      />
    </>
  )
}

const batchName = (b: Batch) =>
  [b.code && `Lô ${b.code}`, b.expiresOn ? `hạn ${date(b.expiresOn)}` : 'không có hạn', b.receiptCode].filter(Boolean).join(', ')
