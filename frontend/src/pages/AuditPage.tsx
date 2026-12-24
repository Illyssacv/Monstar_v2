import { useState } from 'react'
import { qs } from '../api/client'
import type { AuditEntry } from '../api/types'
import { useApi } from '../api/useApi'
import { KeyedTable } from '../components/DataTable'
import { LoadError, PageHeader } from '../components/ui'
import type { InputChange } from '../lib/form'
import { dateTime, isoDate, today } from '../lib/format'

const weekAgo = () => {
  const d = new Date()
  d.setDate(d.getDate() - 6)
  return isoDate(d)
}

/** Nhật ký thao tác: ai hủy đơn, sửa giá, chỉnh kho, đổi tài khoản (Manager). */
export default function AuditPage() {
  const [draft, setDraft] = useState(() => ({ from: weekAgo(), to: today(), q: '' }))
  const [filter, setFilter] = useState(draft)
  const entries = useApi<AuditEntry[]>('/audit' + qs(filter))
  const bind = (name: keyof typeof draft) => ({
    value: draft[name],
    onChange: (e: InputChange) => setDraft((d) => ({ ...d, [name]: e.target.value })),
  })

  return (
    <>
      <PageHeader title="Nhật ký" />
      <form
        className="toolbar"
        onSubmit={(e) => {
          e.preventDefault()
          setFilter(draft)
          entries.reload()
        }}
      >
        <input type="date" aria-label="Từ ngày" required {...bind('from')} />
        <input type="date" aria-label="Đến ngày" required {...bind('to')} />
        <input
          className="grow"
          type="search"
          aria-label="Tìm trong nhật ký"
          placeholder="Tài khoản, thao tác, sản phẩm, mã hóa đơn..."
          {...bind('q')}
        />
        <button type="submit" className="btn btn-primary">
          Lọc
        </button>
      </form>
      <LoadError of={entries} />
      <KeyedTable
        rows={entries.data}
        rowKey={(e) => e.at + e.action + e.target}
        loading={entries.loading}
        empty="Chưa có thao tác nào trong khoảng này"
        columns={[
          { header: 'Thời gian', cell: (e) => dateTime(e.at), nowrap: true },
          { header: 'Tài khoản', cell: (e) => e.username },
          { header: 'Thao tác', cell: (e) => <span className="strong">{e.action}</span>, nowrap: true },
          { header: 'Đối tượng', cell: (e) => e.target },
          { header: 'Chi tiết', cell: (e) => e.detail },
        ]}
      />
    </>
  )
}
