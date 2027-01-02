import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { api, errorMessage, qs } from '../api/client'
import type { Appointment } from '../api/types'
import { useApi } from '../api/useApi'
import { FormDialog } from '../components/Dialog'
import { useFeedback } from '../components/FeedbackContext'
import { DayNav } from '../components/pets/DayNav'
import { PetFace } from '../components/pets/PetFace'
import { Badge, Banner, Card, Field, LoadError, PageHeader } from '../components/ui'
import { number, today, trimToNull } from '../lib/format'
import { APPOINTMENT_STATUS } from '../lib/labels'
import { describePet, serviceNames, timeRange } from '../lib/pets'

/** Việc trong ngày của người đang đăng nhập và các bé đang ở khách sạn. Không có thông tin liên hệ của khách (Assistant+). */
export default function MyWorkPage() {
  const feedback = useFeedback()
  const [params, setParams] = useSearchParams()
  const day = params.get('date') ?? today()
  const jobs = useApi<Appointment[]>('/appointments/mine' + qs({ date: day }), { live: ['services'] })
  const [busyId, setBusyId] = useState<number | null>(null)
  const [finishing, setFinishing] = useState<Appointment | null>(null)
  const own = jobs.data?.filter((a) => !a.roomId) ?? []
  const stays = jobs.data?.filter((a) => a.roomId) ?? []

  async function start(a: Appointment) {
    setBusyId(a.id)
    try {
      await api.put(`/appointments/${a.id}/work`, { status: 'DOING' })
    } catch (err) {
      feedback.error(errorMessage(err))
    }
    setBusyId(null)
    jobs.reload()
  }

  const card = (a: Appointment) => {
    const status = a.roomId && a.status === 'DOING' ? { label: 'Đang ở', tone: 'warn' as const } : APPOINTMENT_STATUS[a.status]
    return (
      <Card key={a.id}>
        <div className="pet-head">
          <PetFace species={a.species} />
          <div className="grow">
            <h3 className="section-title">
              {a.petName}
              {a.roomName && `, ${a.roomName}`}
            </h3>
            <span className="muted">{describePet(a)}</span>
          </div>
          <Badge of={status} />
        </div>
        <p>
          <strong>{timeRange(a)}</strong>
          <br />
          {serviceNames(a)}
        </p>
        {a.allergies && <Banner tone="error">Dị ứng: {a.allergies}</Banner>}
        {(a.staffNote || a.note) && <p className="muted">{[a.staffNote, a.note && `Khách dặn: ${a.note}`].filter(Boolean).join('. ')}</p>}
        {a.resultNote && <p className="muted">Ghi chú: {a.resultNote}</p>}
        {a.status === 'CONFIRMED' && (
          <button type="button" className="btn btn-ghost btn-block" disabled={busyId === a.id} onClick={() => start(a)}>
            {a.roomId ? 'Nhận bé vào ở' : 'Bắt đầu làm'}
          </button>
        )}
        {a.status === 'DOING' && (
          <button type="button" className="btn btn-primary btn-block" onClick={() => setFinishing(a)}>
            {a.roomId ? 'Trả bé cho chủ' : 'Làm xong'}
          </button>
        )}
      </Card>
    )
  }

  return (
    <>
      <PageHeader title="Việc hôm nay">
        <DayNav value={day} onChange={(d) => setParams({ date: d }, { replace: true })} />
      </PageHeader>
      <LoadError of={jobs} />
      {own.length > 0 && (
        <h2 className="section-title">
          Lịch của tôi, xong {number(own.filter((a) => a.status === 'DONE').length)}/{number(own.length)}
        </h2>
      )}
      {jobs.data && own.length === 0 && <p className="empty">Bạn không có lịch dịch vụ nào trong ngày này</p>}
      <div className="packing">{own.map(card)}</div>
      {stays.length > 0 && (
        <>
          <h2 className="section-title">Khách sạn ({number(stays.length)})</h2>
          <div className="packing">{stays.map(card)}</div>
        </>
      )}
      {finishing && (
        <FormDialog<{ note: string }>
          title={finishing.roomId ? `Trả ${finishing.petName}` : `Làm xong cho ${finishing.petName}`}
          size="small"
          submitLabel="Xong"
          onClose={() => setFinishing(null)}
          onSubmit={async (v) => {
            await api.put(`/appointments/${finishing.id}/work`, { status: 'DONE', note: trimToNull(v.note) })
            setFinishing(null)
            jobs.reload()
          }}
        >
          <Field label="Ghi chú" hint="Khách xem được, ví dụ: lông rối sau tai, đã gỡ" wide>
            <input name="note" maxLength={200} />
          </Field>
        </FormDialog>
      )}
    </>
  )
}
