import { api } from '../../api/client'
import type { StaffToday } from '../../api/types'
import { useApi } from '../../api/useApi'
import { clock, today, trimToNull } from '../../lib/format'
import { FormDialog } from '../Dialog'
import { useFeedback } from '../FeedbackContext'
import { Field, LoadError } from '../ui'

/** Ngày công cần sửa. Để trống `employeeId` khi ghi tay một ngày mới. */
export interface EditableDay {
  employeeId?: number
  employeeName?: string
  workDate?: string
  checkIn?: string | null
  checkOut?: string | null
}

interface Props {
  day: EditableDay
  onSaved: () => void
  onClose: () => void
}

export function EditAttendanceDialog({ day, onSaved, onClose }: Props) {
  const feedback = useFeedback()
  const staff = useApi<StaffToday[]>(day.employeeId ? null : '/attendance/today')

  async function save(values: Record<'employeeId' | 'workDate' | 'checkIn' | 'checkOut' | 'reason', string>) {
    await api.put('/attendance', {
      employeeId: day.employeeId ?? Number(values.employeeId),
      workDate: day.workDate ?? values.workDate,
      checkIn: values.checkIn,
      checkOut: trimToNull(values.checkOut),
      reason: values.reason.trim(),
    })
    feedback.success('Đã lưu giờ công')
    onSaved()
  }

  return (
    <FormDialog title={day.employeeId ? `Sửa giờ công – ${day.employeeName}` : 'Ghi công tay'} onSubmit={save} onClose={onClose}>
      <LoadError of={staff} />
      {!day.employeeId && (
        <Field label="Nhân viên *">
          <select name="employeeId" defaultValue="" required>
            <option value="" disabled>
              -- Chọn nhân viên --
            </option>
            {staff.data?.map((s) => (
              <option key={s.employeeId} value={s.employeeId}>
                {s.fullName}
              </option>
            ))}
          </select>
        </Field>
      )}
      <Field label="Ngày">
        <input name="workDate" type="date" max={today()} defaultValue={day.workDate ?? today()} readOnly={Boolean(day.workDate)} required />
      </Field>
      <Field label="Giờ vào *">
        <input name="checkIn" type="time" defaultValue={day.checkIn ? clock(day.checkIn) : ''} required />
      </Field>
      <Field label="Giờ ra" hint="Để trống nếu chưa ra ca">
        <input name="checkOut" type="time" defaultValue={day.checkOut ? clock(day.checkOut) : ''} />
      </Field>
      <Field label="Lý do *" hint="Lưu vào Nhật ký cùng giờ cũ" wide>
        <input name="reason" maxLength={200} required />
      </Field>
    </FormDialog>
  )
}
