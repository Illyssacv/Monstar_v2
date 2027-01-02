import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { TriangleAlert } from 'lucide-react'
import { api, errorMessage } from '../../api/client'
import type { Appointment, AppointmentStatus } from '../../api/types'
import { date, money, trimToNull } from '../../lib/format'
import { APPOINTMENT_STATUS } from '../../lib/labels'
import { dayOf, describePet, serviceNames, timeRange } from '../../lib/pets'
import { FormDialog } from '../Dialog'
import { useFeedback } from '../FeedbackContext'
import { Badge, Banner, Card, Field } from '../ui'
import { PetFace } from './PetFace'

const NEXT: Partial<Record<AppointmentStatus, { status: AppointmentStatus; label: string; hotel: string }>> = {
  PENDING: { status: 'CONFIRMED', label: 'Xác nhận lịch', hotel: 'Xác nhận lịch' },
  CONFIRMED: { status: 'DOING', label: 'Bắt đầu làm', hotel: 'Nhận bé vào ở' },
  DOING: { status: 'DONE', label: 'Làm xong', hotel: 'Trả bé cho chủ' },
}

interface Props {
  appointment: Appointment
  onChanged: () => void
  onEdit: () => void
}

/** Chi tiết một lịch hẹn và các bước tiếp theo. */
export function AppointmentPanel({ appointment: a, onChanged, onEdit }: Props) {
  const feedback = useFeedback()
  const [busy, setBusy] = useState(false)
  const [cancelling, setCancelling] = useState(false)
  const box = useRef<HTMLDivElement>(null)
  useEffect(() => {
    box.current?.scrollIntoView({ block: 'nearest' }) // không return: trình duyệt mới trả về Promise
  }, [a.id])
  const next = NEXT[a.status]
  const status = a.roomId && a.status === 'DOING' ? { label: 'Đang ở', tone: 'warn' as const } : APPOINTMENT_STATUS[a.status]

  async function move(to: AppointmentStatus) {
    setBusy(true)
    try {
      await api.put(`/appointments/${a.id}/status`, { status: to })
    } catch (err) {
      feedback.error(errorMessage(err))
    }
    setBusy(false)
    onChanged()
  }

  return (
    <div ref={box}>
      <Card>
        <div className="pet-head">
          <PetFace species={a.species} />
          <div className="grow">
            <h2 className="section-title">
              <Link to={`/pets?id=${a.petId}`}>{a.petName}</Link>
            </h2>
            <span className="muted">{describePet(a)}</span>
          </div>
          <Badge of={status} />
        </div>
        {a.allergies && (
          <Banner tone="error">
            <span className="with-icon">
              <TriangleAlert size={18} aria-hidden="true" />
              Dị ứng: {a.allergies}
            </span>
          </Banner>
        )}
        <dl className="facts">
          <dt>Chủ</dt>
          <dd>
            {a.ownerName ?? 'Khách web'}
            {a.ownerPhone && (
              <>
                {', '}
                <a href={`tel:${a.ownerPhone}`}>{a.ownerPhone}</a>
              </>
            )}
          </dd>
          <dt>{a.roomId ? 'Ở' : 'Giờ'}</dt>
          <dd>{a.roomId ? timeRange(a) : `${timeRange(a)}, ${date(dayOf(a.startsAt))}`}</dd>
          <dt>{a.roomId ? 'Phòng' : 'Người làm'}</dt>
          <dd>{a.roomName ?? a.employeeName}</dd>
          <dt>Dịch vụ</dt>
          <dd>{serviceNames(a)}</dd>
          <dt>Đặt từ</dt>
          <dd>{a.online ? 'Web khách' : 'Tại quầy'}</dd>
          {a.staffNote && (
            <>
              <dt>Lưu ý</dt>
              <dd>{a.staffNote}</dd>
            </>
          )}
          {a.note && (
            <>
              <dt>Dặn dò</dt>
              <dd>{a.note}</dd>
            </>
          )}
          {a.resultNote && (
            <>
              <dt>Kết quả</dt>
              <dd>{a.resultNote}</dd>
            </>
          )}
          {a.cancelReason && (
            <>
              <dt>Lý do hủy</dt>
              <dd>{a.cancelReason}</dd>
            </>
          )}
        </dl>
        <p className="estimate">
          <span>{a.orderCode ? `Đã tính tiền, ${a.orderCode}` : 'Tạm tính'}</span>
          <strong>{money(a.total)}</strong>
        </p>
        {next && (
          <button type="button" className="btn btn-primary btn-block" disabled={busy} onClick={() => move(next.status)}>
            {a.roomId ? next.hotel : next.label}
          </button>
        )}
        {a.status === 'DONE' && !a.orderCode && (
          <Link className="btn btn-primary btn-block" to={`/pos?appointment=${a.id}`}>
            Tính tiền
          </Link>
        )}
        {a.status !== 'CANCELLED' && !a.orderCode && (
          <div className="pair">
            {a.status !== 'DONE' && (
              <button type="button" className="btn btn-ghost" onClick={onEdit}>
                Đổi lịch
              </button>
            )}
            <button type="button" className="btn btn-danger-ghost" onClick={() => setCancelling(true)}>
              {a.status === 'DONE' ? 'Bỏ, không tính tiền' : 'Hủy lịch'}
            </button>
          </div>
        )}
      </Card>
      {cancelling && (
        <FormDialog<{ reason: string }>
          title={`Hủy lịch của ${a.petName}`}
          size="small"
          submitLabel="Hủy lịch"
          closeLabel="Giữ lại"
          tone="danger"
          onClose={() => setCancelling(false)}
          onSubmit={async (v) => {
            await api.put(`/appointments/${a.id}/status`, { status: 'CANCELLED', note: trimToNull(v.reason) })
            setCancelling(false)
            feedback.success(`Đã hủy lịch của ${a.petName}`)
            onChanged()
          }}
        >
          <Field label="Lý do *" hint={a.online ? 'Khách sẽ nhận lý do này qua email' : undefined} wide>
            <input name="reason" maxLength={200} required />
          </Field>
        </FormDialog>
      )}
    </div>
  )
}
