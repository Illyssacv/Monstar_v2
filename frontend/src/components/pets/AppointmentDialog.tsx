import { useState, type SubmitEvent } from 'react'
import { api, ApiError, newRequestId, qs } from '../../api/client'
import type { Appointment, Groomer, HotelRoom, Pet, PetService, ServiceDay } from '../../api/types'
import { useApi } from '../../api/useApi'
import type { InputChange } from '../../lib/form'
import { clock, localTime, money, number, today, trimToNull } from '../../lib/format'
import { addDays, dayOf, daysUntil, describePet, priceOf, sizeOf } from '../../lib/pets'
import { useFeedback } from '../FeedbackContext'
import { FormDialog } from '../Dialog'
import { Banner, Field, LoadError } from '../ui'

export interface Draft {
  kind: PetService['kind']
  date: string
  time?: string
  employeeId?: number
  roomId?: number
  pet?: Pick<Pet, 'id' | 'name' | 'species' | 'breed' | 'weightKg' | 'allergies'>
  /** Có khi đổi lịch đã đặt. */
  old?: Appointment
}

/** Đặt lịch mới, hoặc đổi giờ, người làm, dịch vụ của một lịch. */
export function AppointmentDialog({ draft, onSaved, onClose }: { draft: Draft; onSaved: (saved: Appointment) => void; onClose: () => void }) {
  const { old } = draft
  const hotel = draft.kind === 'HOTEL'
  const feedback = useFeedback()
  const [requestId] = useState(newRequestId)
  const [pet, setPet] = useState(
    draft.pet ?? (old && { id: old.petId, name: old.petName, species: old.species, breed: old.breed, weightKg: old.weightKg, allergies: old.allergies }),
  )
  const [picked, setPicked] = useState<number[]>(old?.services.map((s) => s.serviceId) ?? [])
  const [date, setDate] = useState(old ? dayOf(old.startsAt) : draft.date)
  const [endDate, setEndDate] = useState(old ? dayOf(old.endsAt) : addDays(draft.date, 1))
  const [time, setTime] = useState(old ? clock(old.startsAt) : (draft.time ?? '09:00'))
  const [worker, setWorker] = useState(String((hotel ? (old?.roomId ?? draft.roomId) : (old?.employeeId ?? draft.employeeId)) ?? ''))
  const services = useApi<PetService[]>('/services')
  const rooms = useApi<HotelRoom[]>(hotel ? '/services/rooms' : null)
  const day = useApi<ServiceDay>(!hotel && date ? '/appointments/day' + qs({ date }) : null)

  const choices = services.data?.filter((s) => s.kind === draft.kind) ?? []
  const chosen = choices.filter((s) => picked.includes(s.id))
  const nights = hotel ? Math.max(0, daysUntil(endDate, date)) : 1
  const total = pet ? chosen.reduce((sum, s) => sum + priceOf(s, sizeOf(pet.weightKg)) * nights, 0) : 0
  const minutes = chosen.reduce((sum, s) => sum + (s.minutes ?? 0), 0)

  async function save(values: { note: string }) {
    if (!pet) throw new Error('Hãy chọn thú cưng')
    if (chosen.length === 0) throw new Error('Hãy chọn dịch vụ')
    const body = {
      petId: pet.id,
      serviceIds: chosen.map((s) => s.id),
      date,
      time: hotel ? null : time,
      endDate: hotel ? endDate : null,
      employeeId: !hotel && worker ? Number(worker) : null,
      roomId: hotel && worker ? Number(worker) : null,
      note: trimToNull(values.note),
      requestId,
    }
    const send = (confirmed: boolean) =>
      old ? api.put<Appointment>(`/appointments/${old.id}`, { ...body, confirmed }) : api.post<Appointment>('/appointments', { ...body, confirmed })
    let saved
    try {
      saved = await send(false)
    } catch (err) {
      if (!(err instanceof ApiError) || err.status !== 428) throw err
      const ok = await feedback.confirm({ title: 'Vẫn đặt lịch?', message: `${err.message}. Bạn vẫn muốn đặt?`, action: 'Vẫn đặt', tone: 'primary' })
      if (!ok) throw new Error('Hãy chọn giờ hoặc người khác', { cause: err })
      saved = await send(true)
    }
    onSaved(saved)
  }

  return (
    <FormDialog
      title={old ? `Đổi lịch của ${old.petName}` : hotel ? 'Đặt phòng khách sạn' : 'Đặt lịch dịch vụ'}
      submitLabel={old ? 'Lưu lịch mới' : 'Đặt lịch'}
      onSubmit={save}
      onClose={onClose}
    >
      <div className="field-wide stack">
        {!pet ? (
          <PetPicker onPick={setPet} />
        ) : (
          <div className="picked-pet">
            <span>
              <strong>{pet.name}</strong> <span className="muted">{describePet(pet)}</span>
            </span>
            {!old && (
              <button type="button" className="link" onClick={() => setPet(undefined)}>
                Chọn bé khác
              </button>
            )}
          </div>
        )}
        {pet?.allergies && <Banner tone="error">Dị ứng: {pet.allergies}</Banner>}
        <LoadError of={services} />
        {services.data && choices.length === 0 && <Banner>Chưa có dịch vụ nào. Quản lý thêm ở tab Bảng giá.</Banner>}
      </div>
      <fieldset className="field field-wide checks">
        <legend className="field-label">Dịch vụ *</legend>
        {choices.map((s) => (
          <label key={s.id} className="check">
            <input
              type={hotel ? 'radio' : 'checkbox'}
              name="service"
              checked={picked.includes(s.id)}
              onChange={(e) => setPicked(hotel ? [s.id] : e.target.checked ? [...picked, s.id] : picked.filter((x) => x !== s.id))}
            />
            <span>
              {s.name}
              {pet && <span className="muted"> {money(priceOf(s, sizeOf(pet.weightKg)))}</span>}
            </span>
          </label>
        ))}
      </fieldset>
      <Field label={hotel ? 'Ngày nhận *' : 'Ngày *'} hint={hotel ? 'Nhận từ 14:00' : undefined}>
        <input type="date" value={date} min={old ? undefined : today()} required onChange={(e) => setDate(e.target.value)} />
      </Field>
      {hotel ? (
        <Field label="Ngày trả *" hint="Trả trước 12:00">
          <input type="date" value={endDate} min={date && addDays(date, 1)} required onChange={(e) => setEndDate(e.target.value)} />
        </Field>
      ) : (
        <Field label="Giờ bắt đầu *" hint={day.data ? `Nhận từ ${localTime(day.data.opens)} tới ${localTime(day.data.closes)}` : undefined}>
          <input type="time" step={900} value={time} required onChange={(e) => setTime(e.target.value)} />
        </Field>
      )}
      <Field label={hotel ? 'Phòng' : 'Người làm'}>
        <select value={worker} onChange={(e: InputChange) => setWorker(e.target.value)}>
          <option value="">{hotel ? 'Phòng trống bất kỳ' : 'Người rảnh bất kỳ'}</option>
          {hotel
            ? rooms.data?.map((r) => (
                <option key={r.id} value={r.id}>
                  {r.name}
                </option>
              ))
            : day.data?.groomers.map((g) => (
                <option key={g.employeeId} value={g.employeeId}>
                  {g.fullName}
                  {workNote(g)}
                </option>
              ))}
        </select>
      </Field>
      <Field label="Dặn dò">
        <input name="note" defaultValue={old?.note ?? ''} maxLength={255} />
      </Field>
      {pet && chosen.length > 0 && (
        <p className="field-wide estimate">
          <span className="muted">{hotel ? `${number(nights)} đêm` : `Khoảng ${number(minutes)} phút`}</span>
          <strong>{money(total)}</strong>
        </p>
      )}
    </FormDialog>
  )
}

function workNote(g: Groomer) {
  if (g.onLeave) return ' (nghỉ phép)'
  return g.hours.length === 0 ? ' (không có ca)' : ''
}

function PetPicker({ onPick }: { onPick: (pet: Pet) => void }) {
  const [q, setQ] = useState('')
  const [keyword, setKeyword] = useState('')
  const pets = useApi<Pet[]>(q ? '/pets' + qs({ q }) : null)

  function search(e: SubmitEvent | React.KeyboardEvent) {
    e.preventDefault()
    setQ(keyword.trim())
  }

  return (
    <div className="stack">
      <Field label="Thú cưng *" hint="Bé chưa có hồ sơ thì thêm ở màn hình Thú cưng trước">
        <span className="input-action">
          <input
            type="search"
            placeholder="Tên bé, tên hoặc số điện thoại chủ"
            autoComplete="off"
            data-autofocus
            value={keyword}
            onChange={(e) => setKeyword(e.target.value)}
            onKeyDown={(e) => e.key === 'Enter' && search(e)}
          />
          <button type="button" className="link" onClick={() => setQ(keyword.trim())}>
            Tìm
          </button>
        </span>
      </Field>
      <LoadError of={pets} />
      {q && pets.data?.length === 0 && <p className="muted">Không tìm thấy bé nào.</p>}
      {q && pets.data && pets.data.length > 0 && (
        <ul className="pet-results">
          {pets.data.slice(0, 8).map((p) => (
            <li key={p.id}>
              <button type="button" onClick={() => onPick(p)}>
                <strong>{p.name}</strong>
                <span className="muted">
                  {describePet(p)}. Chủ: {p.ownerName ?? 'khách web'}
                </span>
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
