import { useState } from 'react'
import { Plus } from 'lucide-react'
import { api, errorMessage } from '../../api/client'
import type { Leave } from '../../api/types'
import { useApi } from '../../api/useApi'
import { useAuth } from '../../auth/AuthContext'
import { date, today, trimToNull } from '../../lib/format'
import { LEAVE_STATUS } from '../../lib/labels'
import { DataTable, type Column } from '../DataTable'
import { FormDialog } from '../Dialog'
import { useFeedback } from '../FeedbackContext'
import { Badge, Field, LoadError } from '../ui'
import { UncoveredShifts } from './UncoveredShifts'

/** Nhân viên gửi và rút đơn của mình; quản lý thấy mọi đơn, duyệt hoặc từ chối. */
export function LeavesTab() {
  const { user, can } = useAuth()
  const isManager = can('MANAGER')
  const feedback = useFeedback()
  const leaves = useApi<Leave[]>('/leaves', { live: ['staff'] })
  const [creating, setCreating] = useState(false)
  const [rejecting, setRejecting] = useState<Leave | null>(null)

  async function create(values: { startDate: string; endDate: string; reason: string }) {
    await api.post('/leaves', { ...values, reason: trimToNull(values.reason) })
    setCreating(false)
    feedback.success('Đã gửi đơn, chờ quản lý duyệt')
    leaves.reload()
  }

  async function act(path: string, body: object | undefined, done: string) {
    try {
      await api.post(path, body)
      feedback.success(done)
    } catch (err) {
      feedback.error(errorMessage(err))
    }
    leaves.reload()
  }

  async function approve(l: Leave) {
    if (l.scheduledShifts > 0) {
      const ok = await feedback.confirm({
        title: 'Duyệt nghỉ phép',
        message: `${l.employeeName} đã được phân ${l.scheduledShifts} ca trong những ngày này. Vẫn duyệt? Duyệt xong, các ca đó hiện ở mục Ca cần người thay để bạn xếp người.`,
        action: 'Vẫn duyệt',
      })
      if (!ok) return
    }
    act(`/leaves/${l.id}/decision`, { approved: true }, `Đã duyệt nghỉ cho ${l.employeeName}`)
  }

  async function reject(values: { note: string }) {
    if (!rejecting) return
    await api.post(`/leaves/${rejecting.id}/decision`, { approved: false, note: values.note })
    setRejecting(null)
    feedback.success(`Đã từ chối đơn của ${rejecting.employeeName}`)
    leaves.reload()
  }

  const columns: Column<Leave>[] = [
    {
      header: 'Nhân viên',
      cell: (l) => <span className="strong">{l.employeeName}</span>,
    },
    {
      header: 'Ngày nghỉ',
      nowrap: true,
      cell: (l) => (l.startDate === l.endDate ? date(l.startDate) : `${date(l.startDate)} – ${date(l.endDate)}`),
    },
    { header: 'Lý do', cell: (l) => l.reason },
    {
      header: 'Trạng thái',
      cell: (l) => (
        <>
          <Badge of={LEAVE_STATUS[l.status]} />
          {l.decisionNote && <div className="muted small">{l.decisionNote}</div>}
          {isManager && l.status === 'PENDING' && l.scheduledShifts > 0 && (
            <div className="text-danger small">Trùng {l.scheduledShifts} ca đã phân</div>
          )}
        </>
      ),
    },
    {
      header: 'Thao tác',
      numeric: true,
      cell: (l) => {
        const canDecide = isManager && (l.status === 'PENDING' || l.status === 'APPROVED')
        const canCancel = l.employeeId === user?.employeeId && l.status === 'PENDING'
        if (!canDecide && !canCancel) return null
        return (
          <div className="row-actions">
            {isManager && l.status === 'PENDING' && (
              <button type="button" className="btn btn-primary btn-small" onClick={() => approve(l)}>
                Duyệt
              </button>
            )}
            {canDecide && (
              <button type="button" className="btn btn-danger-ghost btn-small" onClick={() => setRejecting(l)}>
                {l.status === 'APPROVED' ? 'Hủy duyệt' : 'Từ chối'}
              </button>
            )}
            {canCancel && (
              <button type="button" className="btn btn-ghost btn-small" onClick={() => act(`/leaves/${l.id}/cancel`, undefined, 'Đã rút đơn')}>
                Rút đơn
              </button>
            )}
          </div>
        )
      },
    },
  ]

  return (
    <>
      <div>
        <button type="button" className="btn btn-primary" onClick={() => setCreating(true)}>
          <Plus size={16} aria-hidden="true" />
          Xin nghỉ phép
        </button>
      </div>
      {isManager && <UncoveredShifts />}
      <LoadError of={leaves} />
      <DataTable columns={columns} rows={leaves.data} loading={leaves.loading} empty="Chưa có đơn nghỉ phép" />

      {creating && (
        <FormDialog title="Xin nghỉ phép" submitLabel="Gửi đơn" onSubmit={create} onClose={() => setCreating(false)}>
          <Field label="Từ ngày *">
            <input name="startDate" type="date" defaultValue={today()} required />
          </Field>
          <Field label="Tới hết ngày *">
            <input name="endDate" type="date" defaultValue={today()} required />
          </Field>
          <Field label="Lý do *" wide>
            <input name="reason" maxLength={255} required />
          </Field>
        </FormDialog>
      )}
      {rejecting && (
        <FormDialog
          title={`${rejecting.status === 'APPROVED' ? 'Hủy duyệt' : 'Từ chối'} đơn của ${rejecting.employeeName}`}
          submitLabel={rejecting.status === 'APPROVED' ? 'Hủy duyệt' : 'Từ chối'}
          closeLabel="Đóng"
          tone="danger"
          onSubmit={reject}
          onClose={() => setRejecting(null)}
        >
          <Field label="Lý do *" hint="Nhân viên xem được" wide>
            <input name="note" maxLength={200} required />
          </Field>
        </FormDialog>
      )}
    </>
  )
}
