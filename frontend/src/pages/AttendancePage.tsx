import { useState } from 'react'
import type { Attendance } from '../api/types'
import { useApi } from '../api/useApi'
import { useAuth } from '../auth/AuthContext'
import { DataTable } from '../components/DataTable'
import { EditAttendanceDialog } from '../components/staff/EditAttendanceDialog'
import { LeavesTab } from '../components/staff/LeavesTab'
import { PunchCard } from '../components/staff/PunchCard'
import { ScheduleSection } from '../components/staff/ScheduleSection'
import { TimesheetTab } from '../components/staff/TimesheetTab'
import { LoadError, PageHeader, RowActions } from '../components/ui'
import { clock, date } from '../lib/format'

const TABS = [
  { name: 'Chấm công', view: PunchTab },
  { name: 'Nghỉ phép', view: LeavesTab },
  { name: 'Bảng công', view: TimesheetTab },
]

/** Vào ca, ra ca, lịch làm, nghỉ phép và bảng công tháng. */
export default function AttendancePage() {
  const [tab, setTab] = useState(0)
  const { view: View } = TABS[tab] ?? { view: PunchTab }

  return (
    <>
      <PageHeader title="Chấm công & Lịch làm" />
      <div className="segmented tabs" role="radiogroup" aria-label="Phần của màn hình chấm công">
        {TABS.map((t, i) => (
          <label key={t.name}>
            <input type="radio" name="attendance-tab" checked={tab === i} onChange={() => setTab(i)} />
            <span>{t.name}</span>
          </label>
        ))}
      </div>
      <View />
    </>
  )
}

function PunchTab() {
  const isManager = useAuth().can('MANAGER')
  const attendance = useApi<Attendance[]>(isManager ? '/attendance' : null)
  const [editing, setEditing] = useState<Attendance | null>(null)

  return (
    <>
      <PunchCard onPunched={attendance.reload} />
      <ScheduleSection />
      {isManager && (
        <>
          <h2 className="section-title">Chấm công 7 ngày qua</h2>
          <LoadError of={attendance} />
          <DataTable
            rows={attendance.data}
            loading={attendance.loading}
            empty="Chưa có lượt chấm công"
            columns={[
              { header: 'Nhân viên', cell: (r) => <span className="strong">{r.employeeName}</span> },
              { header: 'Ngày', cell: (r) => date(r.workDate), nowrap: true },
              { header: 'Giờ vào', cell: (r) => clock(r.checkIn) },
              { header: 'Giờ ra', cell: (r) => clock(r.checkOut) },
              { header: 'Quản lý sửa', cell: (r) => r.editReason },
              { header: 'Thao tác', numeric: true, cell: (r) => <RowActions onEdit={() => setEditing(r)} /> },
            ]}
          />
        </>
      )}
      {editing && (
        <EditAttendanceDialog
          day={editing}
          onClose={() => setEditing(null)}
          onSaved={() => {
            setEditing(null)
            attendance.reload()
          }}
        />
      )}
    </>
  )
}
