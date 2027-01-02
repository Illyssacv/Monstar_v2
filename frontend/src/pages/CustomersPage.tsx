import { useState, type SubmitEvent } from 'react'
import { Link } from 'react-router'
import { Plus } from 'lucide-react'
import { api, errorMessage, qs } from '../api/client'
import type { Customer } from '../api/types'
import { useApi } from '../api/useApi'
import { CustomerHistoryDialog } from '../components/CustomerHistoryDialog'
import { DataTable } from '../components/DataTable'
import { FormDialog } from '../components/Dialog'
import { useFeedback } from '../components/FeedbackContext'
import { Field, LoadError, PageHeader, RowActions } from '../components/ui'
import { money, number, trimToNull } from '../lib/format'

/** UC-06 Quản lý khách hàng (Cashier+). */
export default function CustomersPage() {
  const feedback = useFeedback()
  const [keyword, setKeyword] = useState('')
  const [q, setQ] = useState('')
  const [editing, setEditing] = useState<Partial<Customer> | null>(null)
  const [viewing, setViewing] = useState<Customer | null>(null)
  const customers = useApi<Customer[]>('/customers' + qs({ q }), { live: ['orders'] })

  function search(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    setQ(keyword)
    customers.reload()
  }

  async function save(values: Record<'fullName' | 'phone' | 'email' | 'address', string>) {
    const body = {
      fullName: values.fullName.trim(),
      phone: values.phone.trim(),
      email: trimToNull(values.email),
      address: trimToNull(values.address),
    }
    const saved = editing?.id
      ? await api.put<Customer>(`/customers/${editing.id}`, body)
      : await api.post<Customer>('/customers', body)
    setEditing(null)
    feedback.success(`Đã lưu khách hàng: ${saved.fullName}`)
    customers.reload()
  }

  async function remove(c: Customer) {
    const ok = await feedback.confirm({
      title: 'Xóa khách hàng',
      message: `Xóa khách hàng ${c.fullName}?`,
      action: 'Xóa khách hàng',
    })
    if (!ok) return
    try {
      await api.delete(`/customers/${c.id}`)
      feedback.success(`Đã xóa khách hàng: ${c.fullName}`)
      customers.reload()
    } catch (err) {
      feedback.error(errorMessage(err))
    }
  }

  return (
    <>
      <PageHeader title="Khách hàng">
        <button type="button" className="btn btn-primary" onClick={() => setEditing({})}>
          <Plus size={16} aria-hidden="true" />
          Thêm khách
        </button>
      </PageHeader>

      <form className="toolbar" onSubmit={search}>
        <input
          className="grow"
          type="search"
          aria-label="Tìm khách hàng"
          placeholder="Tìm theo tên hoặc số điện thoại..."
          value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
        />
        <button type="submit" className="btn btn-primary">
          Tìm
        </button>
      </form>

      <LoadError of={customers} />
      <DataTable
        rows={customers.data}
        loading={customers.loading}
        empty="Chưa có khách hàng"
        columns={[
          { header: 'Họ tên', cell: (c) => <span className="strong">{c.fullName}</span> },
          { header: 'SĐT', cell: (c) => c.phone, nowrap: true },
          { header: 'Email', cell: (c) => c.email },
          { header: 'Địa chỉ', cell: (c) => c.address },
          { header: 'Hạng', cell: (c) => c.tier },
          { header: 'Đã mua', cell: (c) => money(c.totalSpent), numeric: true, nowrap: true },
          { header: 'Điểm', cell: (c) => number(c.loyaltyPoints), numeric: true },
          {
            header: 'Thao tác',
            numeric: true,
            cell: (c) => (
              <RowActions onEdit={() => setEditing(c)} onDelete={() => remove(c)}>
                <button type="button" className="btn btn-ghost btn-small" onClick={() => setViewing(c)}>
                  Lịch sử
                </button>
                <Link className="btn btn-ghost btn-small" to={`/pets?customerId=${c.id}`}>
                  Thú cưng
                </Link>
              </RowActions>
            ),
          },
        ]}
      />

      {viewing && <CustomerHistoryDialog customer={viewing} onClose={() => setViewing(null)} />}
      {editing && (
        <FormDialog
          title={editing.id ? `Sửa khách hàng #${editing.id}` : 'Thêm khách hàng'}
          onSubmit={save}
          onClose={() => setEditing(null)}
        >
          <Field label="Họ tên *">
            <input name="fullName" defaultValue={editing.fullName} required />
          </Field>
          <Field label="Số điện thoại *">
            <input name="phone" type="tel" defaultValue={editing.phone} required />
          </Field>
          <Field label="Email">
            <input name="email" type="email" defaultValue={editing.email ?? ''} />
          </Field>
          <Field label="Địa chỉ">
            <input name="address" defaultValue={editing.address ?? ''} />
          </Field>
        </FormDialog>
      )}
    </>
  )
}
