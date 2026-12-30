import { useRef, useState } from 'react'
import { api, newRequestId } from '../../api/client'
import type { StaffToday } from '../../api/types'
import { useApi } from '../../api/useApi'
import { useAuth } from '../../auth/AuthContext'
import { trimToNull } from '../../lib/format'
import { FormDialog } from '../Dialog'
import { useFeedback } from '../FeedbackContext'
import { Field, LoadError } from '../ui'

/** Quản lý viết thông báo cho mọi nhân viên hoặc vài người. */
export function NoticeDialog({ onClose }: { onClose: () => void }) {
  const me = useAuth().user?.employeeId
  const feedback = useFeedback()
  const staff = useApi<StaffToday[]>('/attendance/today')
  const [everyone, setEveryone] = useState(true)
  const [picked, setPicked] = useState<number[]>([])
  const attempt = useRef<{ content: string; requestId: string } | null>(null) // lần gửi chưa rõ kết quả

  async function send(values: { title: string; body: string }) {
    const notice = { title: values.title.trim(), body: trimToNull(values.body), employeeIds: everyone ? null : picked }
    const content = JSON.stringify(notice)
    if (attempt.current?.content !== content) attempt.current = { content, requestId: newRequestId() }
    const { recipients } = await api.post<{ recipients: number }>('/inbox/notices', { ...notice, requestId: attempt.current.requestId })
    feedback.success(`Đã gửi thông báo cho ${recipients} người`)
    onClose()
  }

  return (
    <FormDialog title="Tạo thông báo" submitLabel="Gửi thông báo" onSubmit={send} onClose={onClose}>
      <Field label="Tiêu đề *" wide>
        <input name="title" maxLength={150} required />
      </Field>
      <Field label="Nội dung" wide>
        <textarea name="body" rows={5} maxLength={1000} />
      </Field>
      <fieldset className="field field-wide recipients">
        <legend>Người nhận</legend>
        <label className="check">
          <input type="checkbox" checked={everyone} onChange={(e) => setEveryone(e.target.checked)} />
          Tất cả nhân viên
        </label>
        <LoadError of={staff} />
        {!everyone &&
          staff.data
            ?.filter((s) => s.employeeId !== me)
            .map((s) => (
              <label key={s.employeeId} className="check">
                <input
                  type="checkbox"
                  checked={picked.includes(s.employeeId)}
                  onChange={(e) =>
                    setPicked((ids) => (e.target.checked ? [...ids, s.employeeId] : ids.filter((id) => id !== s.employeeId)))
                  }
                />
                {s.fullName}
              </label>
            ))}
      </fieldset>
    </FormDialog>
  )
}
