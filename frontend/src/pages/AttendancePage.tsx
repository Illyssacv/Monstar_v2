import { useState } from 'react'
import { useSearchParams } from 'react-router'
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
  { id: 'punch', name: 'Chấm công', view: PunchTab },
  { id: 'leaves', name: 'Nghỉ phép', view: LeavesTab },
  { id: 'timesheet', name: 'Bảng công', view: TimesheetTab },
]

/** Vào ca, ra ca, lịch làm, nghỉ phép và bảng công tháng. Tab nằm trên địa chỉ để thư mở đúng chỗ. */
export default function AttendancePage() {
  const [params, setParams] = useSearchParams()
  const tab = TABS.find((t) => t.id === params.get('tab')) ?? TABS[0]
  const View = tab?.view ?? PunchTab

  return (
    <>
      <PageHeader title="Chấm công & Lịch làm" />
      <div className="segmented tabs" role="radiogroup" aria-label="Phần của màn hình chấm công">
        {TABS.map((t) => (
          <label key={t.id}>
            <input type="radio" name="attendance-tab" checked={tab === t} onChange={() => setParams({ tab: t.id }, { replace: true })} />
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
