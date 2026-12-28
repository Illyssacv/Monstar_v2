import { useState } from 'react'
import { api } from '../../api/client'
import type { Batch } from '../../api/types'
import { useApi } from '../../api/useApi'
import { useAuth } from '../../auth/AuthContext'
import { expiryStatus } from '../../lib/expiry'
import { date, money, number, parseMoney, trimToNull } from '../../lib/format'
import { DataTable, type Column } from '../DataTable'
import { FormDialog } from '../Dialog'
import { useFeedback } from '../FeedbackContext'
import { Badge, Field, LoadError, MoneyInput, RowActions } from '../ui'

/** Các lô còn hàng, xếp theo sản phẩm rồi theo hạn dùng (đúng thứ tự sẽ bán). Quản lý xem và sửa được giá nhập. */
export function BatchesTab() {
  const isManager = useAuth().can('MANAGER')
  const feedback = useFeedback()
  const batches = useApi<Batch[]>('/inventory/batches', { live: ['products'] })
  const [keyword, setKeyword] = useState('')
  const [editing, setEditing] = useState<Batch | null>(null)
  const word = keyword.trim().toLowerCase()
  const rows = batches.data?.filter((b) => `${b.productName} ${b.code ?? ''} ${b.receiptCode ?? ''}`.toLowerCase().includes(word)) ?? null

  async function save(values: { code: string; expiresOn: string; unitCost: string }) {
    if (!editing) return
    await api.put(`/inventory/batches/${editing.id}`, {
      code: trimToNull(values.code),
      expiresOn: trimToNull(values.expiresOn),
      unitCost: values.unitCost.trim() ? parseMoney(values.unitCost) : null,
    })
    setEditing(null)
    feedback.success(`Đã lưu lô hàng của ${editing.productName}`)
    batches.reload()
  }

  const columns: Column<Batch>[] = [
    { header: 'Sản phẩm', cell: (b) => <span className="strong">{b.productName}</span> },
    { header: 'Số lô', cell: (b) => b.code },
    {
      header: 'Hạn sử dụng',
      nowrap: true,
      cell: (b) => {
        if (!b.expiresOn) return null
        const status = expiryStatus(b)
        return (
          <>
            {date(b.expiresOn)} {status && <Badge of={status} />}
          </>
        )
      },
    },
    {
      header: 'Còn / Nhập',
      numeric: true,
      nowrap: true,
      cell: (b) => (
        <>
          <b>{number(b.remaining)}</b> / {number(b.quantity)} {b.unit}
        </>
      ),
    },
    {
      header: 'Nguồn',
      cell: (b) => (
        <>
          {b.receiptCode ?? 'Tồn trước đó'}
          {b.supplierName && <div className="muted small">{b.supplierName}</div>}
        </>
      ),
    },
  ]
  if (isManager) {
    columns.push(
      {
        header: 'Giá nhập',
        numeric: true,
        nowrap: true,
        cell: (b) => (b.unitCost === null ? <span className="badge badge-warn">Chưa có</span> : money(b.unitCost)),
      },
      { header: 'Thao tác', numeric: true, cell: (b) => <RowActions onEdit={() => setEditing(b)} /> },
    )
  }

  return (
    <>
      <div className="toolbar">
        <input
          className="grow"
          type="search"
          aria-label="Tìm lô hàng"
          placeholder="Tìm theo tên sản phẩm, số lô, mã phiếu nhập..."
          value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
        />
      </div>
      <LoadError of={batches} />
      <DataTable rows={rows} loading={batches.loading} empty="Không có lô hàng nào" columns={columns} />

      {editing && (
        <FormDialog title={`Sửa lô hàng – ${editing.productName}`} onSubmit={save} onClose={() => setEditing(null)}>
          <Field label="Số lô">
            <input name="code" defaultValue={editing.code ?? ''} maxLength={50} />
          </Field>
          <Field label="Hạn sử dụng">
            <input name="expiresOn" type="date" defaultValue={editing.expiresOn ?? ''} />
          </Field>
          <Field label="Giá nhập (đ)" hint="Chỉ áp dụng cho các lần bán sau, lãi của hóa đơn cũ không đổi" wide>
            <MoneyInput name="unitCost" defaultValue={editing.unitCost ?? ''} />
          </Field>
        </FormDialog>
      )}
    </>
  )
}
