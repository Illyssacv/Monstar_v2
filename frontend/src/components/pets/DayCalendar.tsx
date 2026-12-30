import type { Appointment, Groomer, ServiceDay } from '../../api/types'
import { localTime } from '../../lib/format'
import { serviceNames, timeRange } from '../../lib/pets'
import { APPOINTMENT_STATUS } from '../../lib/labels'

/** Mỗi hàng của lưới là 15 phút. */
const STEP = 15
const toMinutes = (time: string) => Number(time.slice(0, 2)) * 60 + Number(time.slice(3, 5))
const fromMinutes = (m: number) => `${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`
const minuteOf = (iso: string) => new Date(iso).getHours() * 60 + new Date(iso).getMinutes()

interface Props {
  day: ServiceDay
  selectedId: number | null
  onSelect: (a: Appointment) => void
  onBook: (time: string, employeeId: number) => void
}

/** Lịch trong ngày, mỗi người chăm sóc một cột. Bấm chỗ trống để đặt lịch vào giờ đó. */
export function DayCalendar({ day, selectedId, onSelect, onBook }: Props) {
  const start = Math.floor(toMinutes(day.opens) / 60) * 60
  const end = Math.ceil(toMinutes(day.closes) / 60) * 60
  const row = (minute: number) => Math.min(Math.max(Math.round((minute - start) / STEP), 0), (end - start) / STEP) + 2
  const hours = Array.from({ length: (end - start) / 60 }, (_, i) => start + i * 60)
  const columns = `56px repeat(${day.groomers.length}, minmax(150px, 1fr))`

  return (
    <div className="calendar-wrap">
      <div className="calendar" style={{ gridTemplateColumns: columns, gridTemplateRows: `auto repeat(${(end - start) / STEP}, 19px)` }}>
        {hours.map((h) => (
          <span key={h} className="calendar-hour" style={{ gridRow: `${row(h)} / span 4` }}>
            {localTime(fromMinutes(h))}
          </span>
        ))}
        {day.groomers.map((g, index) => {
          const column = index + 2
          const own = day.appointments.filter((a) => a.employeeId === g.employeeId)
          return [
            <div key={`head-${g.employeeId}`} className="calendar-head" style={{ gridColumn: column }}>
              <strong>{g.fullName}</strong>
              <span className="muted small">{headNote(g, own.length)}</span>
            </div>,
            ...hours.flatMap((h) =>
              [h, h + 30].map((m) => (
                <button
                  key={`slot-${g.employeeId}-${m}`}
                  type="button"
                  className="calendar-slot"
                  tabIndex={-1} // dùng bàn phím thì có nút Đặt lịch phía trên
                  aria-label={`Đặt lịch ${fromMinutes(m)} cho ${g.fullName}`}
                  style={{ gridColumn: column, gridRow: `${row(m)} / span 2` }}
                  onClick={() => onBook(fromMinutes(m), g.employeeId)}
                />
              )),
            ),
            ...gaps(g, start, end).map(([from, to]) => (
              <span key={`off-${g.employeeId}-${from}`} className="calendar-off" style={{ gridColumn: column, gridRow: `${row(from)} / ${row(to)}` }}>
                {g.onLeave ? 'Nghỉ phép' : 'Không có ca'}
              </span>
            )),
            ...own.map((a) => {
              const from = row(minuteOf(a.startsAt))
              const to = Math.max(row(minuteOf(a.endsAt)), from + 1)
              return (
                <button
                  key={a.id}
                  type="button"
                  className={`visit visit-${a.status.toLowerCase()}`}
                  aria-pressed={a.id === selectedId}
                  style={{ gridColumn: column, gridRow: `${from} / ${to}` }}
                  onClick={() => onSelect(a)}
                >
                  <strong>
                    {a.petName} · {timeRange(a)}
                  </strong>
                  {to - from > 2 && <span>{serviceNames(a)}</span>}
                  <span className="sr-only">{APPOINTMENT_STATUS[a.status].label}</span>
                </button>
              )
            }),
          ]
        })}
      </div>
    </div>
  )
}

function headNote(g: Groomer, count: number) {
  if (g.onLeave) return 'Nghỉ phép'
  return count > 0 ? `${count} lịch` : 'Chưa có lịch'
}

/** Các khoảng giờ trong ngày mà người này không làm. */
function gaps(g: Groomer, start: number, end: number) {
  const result: [number, number][] = []
  let from = start
  for (const h of g.hours) {
    if (toMinutes(h.from) > from) result.push([from, Math.min(toMinutes(h.from), end)])
    from = Math.max(from, toMinutes(h.to))
  }
  if (from < end) result.push([from, end])
  return result
}
