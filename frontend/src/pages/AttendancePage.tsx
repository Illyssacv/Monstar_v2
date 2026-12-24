import { useState, type SubmitEvent } from 'react'
import { Plus } from 'lucide-react'
import { api, errorMessage, qs } from '../api/client'
import type { Attendance, Employee, ScanResult, Schedule, ShiftType } from '../api/types'
import { useApi } from '../api/useApi'
import { useAuth } from '../auth/AuthContext'
import { DataTable, type Column } from '../components/DataTable'
import { useFeedback } from '../components/FeedbackContext'
import { Banner, Card, LoadError, PageHeader, RowActions, type Tone } from '../components/ui'
import { clock, date, localTime, today } from '../lib/format'

/** Quét thẻ chấm công + lịch làm 7 ngày tới + phân ca và bảng chấm công (Manager). */
export default function AttendancePage() {
  const isManager = useAuth().can('MANAGER')
  const feedback = useFeedback()
  const schedules = useApi<Schedule[]>('/schedules' + qs({ from: today() }))
  const attendance = useApi<Attendance[]>(isManager ? '/attendance' : null)

  const [cardCode, setCardCode] = useState('')
  const [scanResult, setScanResult] = useState<{ tone: Tone; text: string } | null>(null)

  async function scan(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    const code = cardCode.trim()
    if (!code) return
    setCardCode('') // sẵn sàng cho thẻ kế tiếp
    try {
      const { action, record } = await api.post<ScanResult>('/attendance/scan', { cardCode: code })
      const isIn = action === 'CHECK_IN'
      setScanResult({
        tone: 'success',
        text: `${isIn ? 'Check-in' : 'Check-out'}: ${record.employeeName} lúc ${clock(isIn ? record.checkIn : record.checkOut)}`,
      })
      attendance.reload()
    } catch (err) {
      setScanResult({ tone: 'error', text: errorMessage(err) })
    }
  }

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
      <PageHeader title="Chấm công & Lịch làm" />

      <Card>
        <form className="toolbar" onSubmit={scan}>
          <input
            className="grow"
            aria-label="Mã thẻ nhân viên"
            placeholder="Quét mã thẻ nhân viên rồi nhấn Enter..."
            autoComplete="off"
            autoFocus
            value={cardCode}
            onChange={(e) => setCardCode(e.target.value)}
          />
          <button type="submit" className="btn btn-primary">
            Chấm công
          </button>
        </form>
        {scanResult && <Banner tone={scanResult.tone}>{scanResult.text}</Banner>}
      </Card>

      <h2 className="section-title">Lịch làm 7 ngày tới</h2>
      {isManager && <AssignShiftForm onAssigned={schedules.reload} />}
      <LoadError of={schedules} />
      <DataTable
        columns={scheduleColumns}
        rows={schedules.data}
        loading={schedules.loading}
        empty="Chưa có lịch làm"
      />

      {isManager && (
        <>
          <h2 className="section-title">Bảng chấm công 7 ngày qua</h2>
          <LoadError of={attendance} />
          <DataTable
            rows={attendance.data}
            loading={attendance.loading}
            empty="Chưa có bản ghi chấm công"
            columns={[
              { header: 'Ngày', cell: (r) => date(r.workDate), nowrap: true },
              { header: 'Nhân viên', cell: (r) => <span className="strong">{r.employeeName}</span> },
              { header: 'Check-in', cell: (r) => clock(r.checkIn) },
              { header: 'Check-out', cell: (r) => clock(r.checkOut) },
            ]}
          />
        </>
      )}
    </>
  )
}

function AssignShiftForm({ onAssigned }: { onAssigned: () => void }) {
  const feedback = useFeedback()
  const employees = useApi<Employee[]>('/employees')
  const shifts = useApi<ShiftType[]>('/shift-types')
  const [busy, setBusy] = useState(false)

  async function submit(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    const form = new FormData(e.currentTarget)
    setBusy(true)
    try {
      const created = await api.post<Schedule>('/schedules', {
        employeeId: Number(form.get('employeeId')),
        shiftTypeId: Number(form.get('shiftTypeId')),
        workDate: form.get('workDate'),
      })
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
