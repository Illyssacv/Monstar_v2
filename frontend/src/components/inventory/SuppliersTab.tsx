import { useState } from 'react'
import { Plus } from 'lucide-react'
import { api, errorMessage } from '../../api/client'
import type { Supplier } from '../../api/types'
import { useApi } from '../../api/useApi'
import { trimToNull } from '../../lib/format'
import { DataTable } from '../DataTable'
import { FormDialog } from '../Dialog'
import { useFeedback } from '../FeedbackContext'
import { Field, LoadError, RowActions } from '../ui'

/** Quản lý nhà cung cấp (Manager). */
export function SuppliersTab() {
  const feedback = useFeedback()
  const suppliers = useApi<Supplier[]>('/suppliers')
  const [editing, setEditing] = useState<Partial<Supplier> | null>(null)

  async function save(values: Record<'name' | 'phone' | 'address' | 'note', string>) {
    const body = {
      name: values.name.trim(),
      phone: trimToNull(values.phone),
      address: trimToNull(values.address),
      note: trimToNull(values.note),
    }
    const saved = editing?.id
      ? await api.put<Supplier>(`/suppliers/${editing.id}`, body)
      : await api.post<Supplier>('/suppliers', body)
    setEditing(null)
    feedback.success(`Đã lưu nhà cung cấp: ${saved.name}`)
    suppliers.reload()
  }

  async function remove(s: Supplier) {
    const ok = await feedback.confirm({
      title: 'Xóa nhà cung cấp',
      message: `Xóa ${s.name}? Các phiếu nhập cũ vẫn giữ tên nhà cung cấp.`,
      action: 'Xóa nhà cung cấp',
    })
    if (!ok) return
    try {
      await api.delete(`/suppliers/${s.id}`)
      feedback.success(`Đã xóa nhà cung cấp: ${s.name}`)
      suppliers.reload()
    } catch (err) {
      feedback.error(errorMessage(err))
    }
  }

  return (
    <>
      <div>
        <button type="button" className="btn btn-primary" onClick={() => setEditing({})}>
          <Plus size={16} aria-hidden="true" />
          Thêm nhà cung cấp
        </button>
      </div>
      <LoadError of={suppliers} />
      <DataTable
        rows={suppliers.data}
        loading={suppliers.loading}
        empty="Chưa có nhà cung cấp"
        columns={[
          { header: 'Tên', cell: (s) => <span className="strong">{s.name}</span> },
          { header: 'SĐT', cell: (s) => s.phone, nowrap: true },
          { header: 'Địa chỉ', cell: (s) => s.address },
          { header: 'Ghi chú', cell: (s) => s.note },
          {
            header: 'Thao tác',
            numeric: true,
            cell: (s) => <RowActions onEdit={() => setEditing(s)} onDelete={() => remove(s)} />,
          },
        ]}
      />
      {editing && (
        <FormDialog
          title={editing.id ? `Sửa nhà cung cấp #${editing.id}` : 'Thêm nhà cung cấp'}
          onSubmit={save}
          onClose={() => setEditing(null)}
        >
          <Field label="Tên *">
            <input name="name" defaultValue={editing.name} maxLength={100} required />
          </Field>
          <Field label="Số điện thoại">
            <input name="phone" type="tel" defaultValue={editing.phone ?? ''} />
          </Field>
          <Field label="Địa chỉ" wide>
            <input name="address" defaultValue={editing.address ?? ''} maxLength={255} />
          </Field>
          <Field label="Ghi chú" wide>
            <input name="note" defaultValue={editing.note ?? ''} maxLength={255} />
          </Field>
        </FormDialog>
      )}
    </>
  )
}
