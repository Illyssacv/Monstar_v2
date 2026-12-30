import { useState } from 'react'
import { FileSpreadsheet } from 'lucide-react'
import { download, errorMessage } from '../../api/client'
import type { Timesheet, TimesheetDay } from '../../api/types'
import { useApi } from '../../api/useApi'
import { useAuth } from '../../auth/AuthContext'
import { clock, date, duration, number, today } from '../../lib/format'
import { DataTable, KeyedTable, type Column } from '../DataTable'
import { Dialog } from '../Dialog'
import { useFeedback } from '../FeedbackContext'
import { LoadError } from '../ui'
import { EditAttendanceDialog, type EditableDay } from './EditAttendanceDialog'

/** Bảng công tháng. Nhân viên chỉ thấy của mình; quản lý thấy mọi người, sửa từng ngày và xuất Excel. */
export function TimesheetTab() {
  const isManager = useAuth().can('MANAGER')
  const feedback = useFeedback()
  const [month, setMonth] = useState(() => today().slice(0, 7))
  const sheets = useApi<Timesheet[]>(month ? `/timesheet?month=${month}` : null, { live: ['staff'] })
  const [openId, setOpenId] = useState<number | null>(null)
  const [editing, setEditing] = useState<EditableDay | null>(null)
  const open = sheets.data?.find((t) => t.employeeId === openId)

  async function exportExcel() {
    try {
      await download(`/timesheet.xlsx?month=${month}`, `bang-cong_${month}.xlsx`)
    } catch (err) {
      feedback.error(errorMessage(err))
    }
  }

  const dayColumns: Column<TimesheetDay>[] = [
    { header: 'Ngày', cell: (d) => <span className="strong">{date(d.date)}</span>, nowrap: true },
    { header: 'Ca', cell: (d) => d.shifts.join(', ') || null },
    { header: 'Vào – Ra', nowrap: true, cell: (d) => d.checkIn && `${clock(d.checkIn)} – ${d.checkOut ? clock(d.checkOut) : '?'}` },
    { header: 'Giờ công', numeric: true, nowrap: true, cell: (d) => (d.workedMinutes > 0 ? duration(d.workedMinutes) : null) },
    { header: 'Ghi chú', cell: (d) => notes(d).join(', ') || null },
  ]
  if (isManager) {
    dayColumns.push({
      header: 'Thao tác',
      numeric: true,
      cell: (d) =>
        d.date <= today() && (
          <button
            type="button"
            className="btn btn-ghost btn-small"
            onClick={() =>
              open &&
              setEditing({
                employeeId: open.employeeId,
                employeeName: open.employeeName,
                workDate: d.date,
                checkIn: d.checkIn,
                checkOut: d.checkOut,
              })
            }
          >
            Sửa
          </button>
        ),
    })
  }

  return (
    <>
      <div className="toolbar">
        <input type="month" aria-label="Tháng" value={month} max={today().slice(0, 7)} onChange={(e) => setMonth(e.target.value)} />
        {isManager && (
          <>
            <button type="button" className="btn btn-ghost" onClick={() => setEditing({})}>
              Ghi công tay
            </button>
            <button type="button" className="btn btn-ghost" disabled={!month} onClick={exportExcel}>
              <FileSpreadsheet size={16} aria-hidden="true" />
              Xuất Excel
            </button>
          </>
        )}
      </div>
      <p className="muted small">
        Giờ công chỉ tính phần làm trong ca đã phân. Ngày thiếu giờ ra tính 0 giờ cho tới khi quản lý sửa.
      </p>
      <LoadError of={sheets} />
      <KeyedTable
        rows={sheets.data}
        loading={sheets.loading}
        rowKey={(t) => t.employeeId}
        empty="Chưa có dữ liệu"
        onRowClick={(t) => setOpenId(t.employeeId)}
        columns={[
          {
            header: 'Nhân viên',
            cell: (t) => (
              <button type="button" className="link">
                {t.employeeName}
              </button>
            ),
          },
          { header: 'Ngày công', numeric: true, cell: (t) => number(t.workDays) },
          { header: 'Giờ công', numeric: true, nowrap: true, cell: (t) => <b>{duration(t.workedMinutes)}</b> },
          { header: 'Ngoài lịch', numeric: true, nowrap: true, cell: (t) => duration(t.outsideMinutes) },
          { header: 'Đi trễ', numeric: true, nowrap: true, cell: (t) => times(t.lateCount, t.lateMinutes) },
          { header: 'Về sớm', numeric: true, nowrap: true, cell: (t) => times(t.earlyCount, t.earlyMinutes) },
          { header: 'Thiếu giờ ra', numeric: true, cell: (t) => number(t.missingCheckOuts) },
          { header: 'Vắng', numeric: true, nowrap: true, cell: (t) => `${number(t.absentShifts)} ca` },
          { header: 'Nghỉ phép', numeric: true, nowrap: true, cell: (t) => `${number(t.leaveDays)} ngày` },
        ]}
      />

      {open && !editing && (
        <Dialog title={`${open.employeeName} – tháng ${date(month)}`} size="large" onClose={() => setOpenId(null)}>
          <div className="dialog-body">
            <DataTable columns={dayColumns} rows={open.days.map((d) => ({ ...d, id: d.date }))} empty="Tháng này chưa có ngày công" />
          </div>
        </Dialog>
      )}
      {editing && (
        <EditAttendanceDialog
          day={editing}
          onClose={() => setEditing(null)}
          onSaved={() => {
            setEditing(null)
            sheets.reload()
          }}
        />
      )}
    </>
  )
}

const times = (count: number, minutes: number) => (count > 0 ? `${number(count)} lần, ${number(minutes)} phút` : '0')

function notes(d: TimesheetDay) {
  const list: string[] = []
  if (d.onLeave) list.push('nghỉ phép')
  if (d.lateMinutes > 0) list.push(`trễ ${number(d.lateMinutes)} phút`)
  if (d.earlyMinutes > 0) list.push(`về sớm ${number(d.earlyMinutes)} phút`)
  if (d.missingCheckOut) list.push('thiếu giờ ra')
  if (d.absentShifts > 0) list.push(`vắng ${number(d.absentShifts)} ca`)
  if (d.outsideMinutes > 0) list.push(`ngoài lịch ${duration(d.outsideMinutes)}`)
  if (d.editReason) list.push(`quản lý sửa: ${d.editReason}`)
  return list
}
