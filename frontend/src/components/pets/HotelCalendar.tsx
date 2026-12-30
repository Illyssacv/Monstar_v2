import type { Appointment, HotelRoom } from '../../api/types'
import { APPOINTMENT_STATUS } from '../../lib/labels'
import { addDays, dayOf, daysUntil, weekday } from '../../lib/pets'

interface Props {
  rooms: HotelRoom[]
  stays: Appointment[]
  from: string
  days: number
  selectedId: number | null
  onSelect: (a: Appointment) => void
  onBook: (day: string, roomId: number) => void
}

/** Mỗi phòng một hàng, mỗi cột là một đêm. Bấm ô trống để đặt phòng từ ngày đó. */
export function HotelCalendar({ rooms, stays, from, days, selectedId, onSelect, onBook }: Props) {
  const list = Array.from({ length: days }, (_, i) => addDays(from, i))
  // Phòng đã xóa mà còn lịch cũ trong khoảng này thì vẫn hiện
  const shown = [...rooms]
  for (const s of stays) if (s.roomId && !shown.some((r) => r.id === s.roomId)) shown.push({ id: s.roomId, name: s.roomName ?? '' })

  return (
    <div className="calendar-wrap">
      <div className="hotel" style={{ gridTemplateColumns: `110px repeat(${days}, minmax(58px, 1fr))` }}>
        {list.map((d, i) => (
          <div key={d} className="calendar-head" style={{ gridColumn: i + 2, gridRow: 1 }}>
            <strong>{d.slice(8)}/{d.slice(5, 7)}</strong>
            <span className="muted small">{weekday(d).replace('Thứ ', 'T. ').replace('Chủ Nhật', 'CN')}</span>
          </div>
        ))}
        {shown.map((room, r) => [
          <strong key={`room-${room.id}`} className="hotel-room" style={{ gridRow: r + 2 }}>
            {room.name}
          </strong>,
          ...list.map((d, i) => (
            <button
              key={`cell-${room.id}-${d}`}
              type="button"
              className="calendar-slot"
              tabIndex={-1}
              aria-label={`Đặt ${room.name} từ ${d.slice(8)}/${d.slice(5, 7)}`}
              style={{ gridColumn: i + 2, gridRow: r + 2 }}
              onClick={() => onBook(d, room.id)}
            />
          )),
          ...stays
            .filter((s) => s.roomId === room.id)
            .flatMap((s) => {
              const start = Math.max(daysUntil(dayOf(s.startsAt), from), 0)
              const end = Math.min(daysUntil(dayOf(s.endsAt), from), days)
              if (end <= start) return [] // đêm cuối là trước ngày đầu đang xem
              return [
                <button
                  key={s.id}
                  type="button"
                  className={`visit visit-${s.status.toLowerCase()}`}
                  aria-pressed={s.id === selectedId}
                  style={{ gridColumn: `${start + 2} / ${end + 2}`, gridRow: r + 2 }}
                  onClick={() => onSelect(s)}
                >
                  <strong>{s.petName}</strong>
                  <span className="sr-only">{APPOINTMENT_STATUS[s.status].label}</span>
                </button>,
              ]
            }),
        ])}
      </div>
    </div>
  )
}
