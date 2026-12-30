import { useState, type SubmitEvent } from 'react'
import { Plus } from 'lucide-react'
import { api, ApiError, errorMessage, qs } from '../../api/client'
import type { Employee, Schedule, ShiftType } from '../../api/types'
import { useApi } from '../../api/useApi'
import { useAuth } from '../../auth/AuthContext'
import { date, localTime, today } from '../../lib/format'
import { DataTable, type Column } from '../DataTable'
import { useFeedback } from '../FeedbackContext'
import { LoadError, RowActions } from '../ui'

/** Lịch làm 7 ngày tới. Nhân viên chỉ thấy lịch của mình, quản lý phân ca được. */
export function ScheduleSection() {
  const isManager = useAuth().can('MANAGER')
  const feedback = useFeedback()
  const schedules = useApi<Schedule[]>('/schedules' + qs({ from: today() }), { live: ['staff'] })

  async function removeSchedule(s: Schedule) {
    const ok = await feedback.confirm({
      title: 'Xóa ca làm',
      message: `Xóa lịch ${s.shiftName} ngày ${date(s.workDate)} của ${s.employeeName}?`,
      action: 'Xóa ca làm',
    })
    if (!ok) return
    try {
      await api.delete(`/schedules/${s.id}`)
      feedback.success('Đã xóa phân ca.')
      schedules.reload()
    } catch (err) {
      feedback.error(errorMessage(err))
    }
  }

  const scheduleColumns: Column<Schedule>[] = [
    { header: 'Ngày', cell: (s) => date(s.workDate), nowrap: true },
    { header: 'Nhân viên', cell: (s) => <span className="strong">{s.employeeName}</span> },
    { header: 'Ca làm', cell: (s) => s.shiftName, nowrap: true },
    { header: 'Giờ', cell: (s) => `${localTime(s.startTime)} – ${localTime(s.endTime)}`, nowrap: true },
  ]
  if (isManager) {
    scheduleColumns.push({
      header: 'Thao tác',
      numeric: true,
      cell: (s) => <RowActions onDelete={() => removeSchedule(s)} />,
    })
  }

  return (
    <>
      <h2 className="section-title">Lịch làm 7 ngày tới</h2>
      {isManager && <AssignShiftForm onAssigned={schedules.reload} />}
      <LoadError of={schedules} />
      <DataTable columns={scheduleColumns} rows={schedules.data} loading={schedules.loading} empty="Chưa có lịch làm" />
    </>
  )
}

function AssignShiftForm({ onAssigned }: { onAssigned: () => void }) {
  const feedback = useFeedback()
  const employees = useApi<Employee[]>('/employees')
  const shifts = useApi<ShiftType[]>('/shift-types')
  const [busy, setBusy] = useState(false)

  /** Trùng ngày nghỉ đã duyệt thì hỏi lại; trả về null nếu quản lý thôi không phân. */
  async function assign(body: object) {
    try {
      return await api.post<Schedule>('/schedules', body)
    } catch (err) {
      if (!(err instanceof ApiError && err.status === 428)) throw err
      const ok = await feedback.confirm({ title: 'Trùng ngày nghỉ phép', message: `${err.message}. Vẫn phân ca?`, action: 'Vẫn phân ca' })
      return ok ? api.post<Schedule>('/schedules', { ...body, confirmed: true }) : null
    }
  }

  async function submit(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    const form = new FormData(e.currentTarget)
    setBusy(true)
    try {
      const created = await assign({
        employeeId: Number(form.get('employeeId')),
        shiftTypeId: Number(form.get('shiftTypeId')),
        workDate: form.get('workDate'),
      })
      if (!created) return
      feedback.success(`Đã phân ca ${created.shiftName} cho ${created.employeeName}`)
      onAssigned()
    } catch (err) {
      feedback.error(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <LoadError of={employees} />
      <LoadError of={shifts} />
      <form className="toolbar" onSubmit={submit}>
        <select name="employeeId" aria-label="Nhân viên" defaultValue="" required>
          <option value="" disabled>
            -- Chọn nhân viên --
          </option>
          {employees.data?.map((e) => (
            <option key={e.id} value={e.id}>
              {e.fullName} ({e.username})
            </option>
          ))}
        </select>
        <select name="shiftTypeId" aria-label="Ca làm" defaultValue="" required>
          <option value="" disabled>
            -- Chọn ca --
          </option>
          {shifts.data?.map((s) => (
            <option key={s.id} value={s.id}>
              {s.name} ({localTime(s.startTime)}-{localTime(s.endTime)})
            </option>
          ))}
        </select>
        <input name="workDate" type="date" aria-label="Ngày làm" defaultValue={today()} required />
        <button type="submit" className="btn btn-primary" disabled={busy}>
          <Plus size={16} aria-hidden="true" />
          Phân ca
        </button>
      </form>
    </>
  )
}
