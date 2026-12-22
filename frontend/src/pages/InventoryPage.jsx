import { useState } from 'react'
import { api } from '../api/client'
import { useApi } from '../api/useApi'
import { DataTable } from '../components/DataTable'
import { useFeedback } from '../components/FeedbackContext'
import { Banner, Card, Field, LoadError, PageHeader } from '../components/ui'
import { dateTime, number, trimToNull } from '../lib/format'
import { INVENTORY_LABELS, LOW_STOCK } from '../lib/labels'

const EMPTY_FORM = { productId: '', type: 'IMPORT', quantity: '1', note: '' }

/** UC-08 Quản lý kho: nhập / xuất / kiểm kê, hàng sắp hết, lịch sử. */
export default function InventoryPage() {
  const feedback = useFeedback()
  const products = useApi('/products', { live: ['products'] })
  const lowStock = useApi(`/products/low-stock?threshold=${LOW_STOCK}`, { live: ['products'] })
  const history = useApi('/inventory/transactions', { live: ['products'] })

  const [form, setForm] = useState(EMPTY_FORM)
  const [error, setError] = useState(null)
  const [busy, setBusy] = useState(false)
  const bind = (name) => ({
    value: form[name],
    onChange: (e) => setForm((f) => ({ ...f, [name]: e.target.value })),
  })

  async function submit(e) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      const updated = await api.post('/inventory/adjust', {
        productId: Number(form.productId),
        type: form.type,
        quantity: Number(form.quantity),
        note: trimToNull(form.note),
      })
      feedback.success(`${updated.name}: tồn kho mới ${number(updated.stockQuantity)}`)
      setForm((f) => ({ ...f, quantity: '1', note: '' }))
      products.reload()
      lowStock.reload()
      history.reload()
    } catch (err) {
      setError(err.message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <PageHeader title="Quản lý kho" />
      <LoadError of={products} />

      <div className="split">
        <Card title="Phiếu kho" className="grow">
          <form className="stack" onSubmit={submit}>
            <div className="form-grid">
              <Field label="Sản phẩm *">
                <select {...bind('productId')} required>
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
              <Field label="Loại phiếu">
                <select {...bind('type')}>
                  <option value="IMPORT">Nhập kho (+)</option>
                  <option value="EXPORT">Xuất kho (hỏng, trả NCC) (-)</option>
                  <option value="ADJUST">Điều chỉnh kiểm kê (+/-)</option>
                </select>
              </Field>
              <Field
                label="Số lượng"
                hint={form.type === 'ADJUST' ? 'Nhập số âm nếu kiểm kê thấy thiếu hàng' : undefined}
              >
                <input
                  type="number"
                  step="1"
                  min={form.type === 'ADJUST' ? undefined : 1}
                  required
                  {...bind('quantity')}
                />
              </Field>
              <Field label="Ghi chú">
                <input {...bind('note')} />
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

        <Card title={`Sắp hết hàng (≤ ${LOW_STOCK})`} className="side">
          <LoadError of={lowStock} />
          {lowStock.data?.length > 0 && (
            <ul className="low-list">
              {lowStock.data.map((p) => (
                <li key={p.id}>
                  <span>{p.name}</span>
                  <strong>
                    {number(p.stockQuantity)} {p.unit}
                  </strong>
                </li>
              ))}
            </ul>
          )}
          {lowStock.data?.length === 0 && <p className="empty">Không có sản phẩm sắp hết hàng</p>}
        </Card>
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
          { header: 'Loại', cell: (t) => INVENTORY_LABELS[t.type] ?? t.type, nowrap: true },
          { header: 'SL', cell: (t) => (t.quantity > 0 ? '+' : '') + number(t.quantity), numeric: true },
          { header: 'Người thực hiện', cell: (t) => t.employeeName },
          { header: 'Ghi chú', cell: (t) => t.note },
        ]}
      />
    </>
  )
}
