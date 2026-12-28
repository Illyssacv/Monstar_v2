import { useRef, useState } from 'react'
import { X } from 'lucide-react'
import { api, newRequestId } from '../../api/client'
import type { Product, Receipt, Supplier } from '../../api/types'
import { useApi } from '../../api/useApi'
import { money, parseMoney, today, trimToNull } from '../../lib/format'
import { FormDialog } from '../Dialog'
import { Field, LoadError, MoneyInput } from '../ui'

interface Line {
  key: number
  product: Product
  quantity: string
  unitCost: string
  expiresOn: string
  batchCode: string
}

/** Phiếu nhập nhiều sản phẩm. Cùng một sản phẩm có hai hạn dùng thì thêm hai dòng. */
export function ReceiptForm({ onSaved, onClose }: { onSaved: (r: Receipt) => void; onClose: () => void }) {
  const suppliers = useApi<Supplier[]>('/suppliers')
  const products = useApi<Product[]>('/products')
  const [lines, setLines] = useState<Line[]>([])
  const [search, setSearch] = useState('')
  const [notFound, setNotFound] = useState(false)
  const nextKey = useRef(0)
  const attempt = useRef<{ content: string; requestId: string } | null>(null) // lần gửi chưa rõ kết quả

  const total = lines.reduce((sum, l) => sum + Number(l.quantity) * parseMoney(l.unitCost), 0)

  function add(product: Product) {
    setLines((all) => [...all, { key: nextKey.current++, product, quantity: '1', unitCost: '', expiresOn: '', batchCode: '' }])
    setSearch('')
    setNotFound(false)
  }

  /** Máy quét gõ barcode rồi Enter; gõ đúng tên trong gợi ý cũng được. */
  function addFromSearch() {
    const text = search.trim().toLowerCase()
    if (!text) return
    const match = products.data?.find((p) => p.barcode === search.trim() || p.name.toLowerCase() === text)
    if (match) add(match)
    else setNotFound(true)
  }

  const change = (key: number, field: 'quantity' | 'unitCost' | 'expiresOn' | 'batchCode', value: string) =>
    setLines((all) => all.map((l) => (l.key === key ? { ...l, [field]: value } : l)))

  async function submit(values: { supplierId: string; note: string }) {
    if (lines.length === 0) throw new Error('Thêm ít nhất một sản phẩm vào phiếu')
    const body = {
      supplierId: values.supplierId ? Number(values.supplierId) : null,
      note: trimToNull(values.note),
      items: lines.map((l) => ({
        productId: l.product.id,
        quantity: Number(l.quantity),
        unitCost: parseMoney(l.unitCost),
        expiresOn: trimToNull(l.expiresOn),
        batchCode: trimToNull(l.batchCode),
      })),
    }
    // Mạng rớt rồi bấm lại đúng phiếu đó: gửi cùng mã để không nhập hai lần
    const content = JSON.stringify(body)
    if (attempt.current?.content !== content) attempt.current = { content, requestId: newRequestId() }
    onSaved(await api.post<Receipt>('/inventory/receipts', { ...body, requestId: attempt.current.requestId }))
  }

  return (
    <FormDialog title="Lập phiếu nhập" submitLabel="Nhập kho" size="wide" onSubmit={submit} onClose={onClose}>
      <LoadError of={suppliers} />
      <LoadError of={products} />
      <Field label="Nhà cung cấp">
        <select name="supplierId" defaultValue="">
          <option value="">Không ghi</option>
          {suppliers.data?.map((s) => (
            <option key={s.id} value={s.id}>
              {s.name}
            </option>
          ))}
        </select>
      </Field>
      <Field label="Ghi chú">
        <input name="note" maxLength={255} />
      </Field>
      <Field
        label="Thêm sản phẩm"
        hint={notFound ? 'Không tìm thấy, hãy chọn tên trong gợi ý' : 'Quét barcode, hoặc gõ tên rồi chọn trong gợi ý'}
        wide
      >
        <input
          list="receipt-products"
          autoComplete="off"
          data-autofocus
          value={search}
          onChange={(e) => {
            const text = e.target.value
            const picked = products.data?.find((p) => p.name === text)
            if (picked) add(picked)
            else setSearch(text)
          }}
          onKeyDown={(e) => {
            if (e.key !== 'Enter') return
            e.preventDefault() // Enter ở ô này là thêm dòng, không phải nhập kho
            addFromSearch()
          }}
        />
        <datalist id="receipt-products">
          {products.data?.map((p) => <option key={p.id} value={p.name} />)}
        </datalist>
      </Field>

      {lines.length > 0 && (
        <div className="table-wrap field-wide">
          <table className="table receipt-lines">
            <thead>
              <tr>
                <th scope="col">Sản phẩm</th>
                <th scope="col">Số lượng</th>
                <th scope="col">Giá nhập (đ)</th>
                <th scope="col">Hạn sử dụng</th>
                <th scope="col">Số lô</th>
                <th scope="col" className="num">
                  Thành tiền
                </th>
                <th scope="col" aria-label="Bỏ dòng" />
              </tr>
            </thead>
            <tbody>
              {lines.map((l) => (
                <tr key={l.key}>
                  <td className="strong">{l.product.name}</td>
                  <td data-label="Số lượng">
                    <input
                      type="number"
                      min="1"
                      step="1"
                      required
                      aria-label={`Số lượng ${l.product.name}`}
                      value={l.quantity}
                      onChange={(e) => change(l.key, 'quantity', e.target.value)}
                    />
                  </td>
                  <td data-label="Giá nhập (đ)">
                    <MoneyInput
                      required
                      aria-label={`Giá nhập ${l.product.name}`}
                      value={l.unitCost}
                      onChange={(e) => change(l.key, 'unitCost', e.target.value)}
                    />
                  </td>
                  <td data-label="Hạn sử dụng">
                    <input
                      type="date"
                      min={today()}
                      aria-label={`Hạn sử dụng ${l.product.name}`}
                      value={l.expiresOn}
                      onChange={(e) => change(l.key, 'expiresOn', e.target.value)}
                    />
                  </td>
                  <td data-label="Số lô">
                    <input
                      maxLength={50}
                      aria-label={`Số lô ${l.product.name}`}
                      value={l.batchCode}
                      onChange={(e) => change(l.key, 'batchCode', e.target.value)}
                    />
                  </td>
                  <td className="num nowrap" data-label="Thành tiền">
                    {l.unitCost ? money(Number(l.quantity) * parseMoney(l.unitCost) || 0) : '—'}
                  </td>
                  <td data-label="Thao tác">
                    <button
                      type="button"
                      className="icon-btn"
                      aria-label={`Bỏ ${l.product.name}`}
                      onClick={() => setLines((all) => all.filter((x) => x.key !== l.key))}
                    >
                      <X size={16} />
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <dl className="totals field-wide">
        <dt className="total-big">Tổng tiền</dt>
        <dd className="total-big">{Number.isNaN(total) ? '—' : money(total)}</dd>
      </dl>
    </FormDialog>
  )
}
