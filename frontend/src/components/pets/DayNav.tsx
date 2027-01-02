import { ChevronLeft, ChevronRight } from 'lucide-react'
import { today } from '../../lib/format'
import { addDays, weekday } from '../../lib/pets'

/** Chọn ngày, kèm nút lùi, tới và về hôm nay. `step`: số ngày mỗi lần bấm. */
export function DayNav({ value, onChange, step = 1 }: { value: string; onChange: (day: string) => void; step?: number }) {
  return (
    <div className="day-nav">
      <button type="button" className="icon-btn icon-btn-dark" aria-label={`Lùi ${step} ngày`} onClick={() => onChange(addDays(value, -step))}>
        <ChevronLeft size={18} />
      </button>
      <label>
        <span>{weekday(value)}</span>
        <input type="date" aria-label="Ngày" value={value} onChange={(e) => e.target.value && onChange(e.target.value)} />
      </label>
      <button type="button" className="icon-btn icon-btn-dark" aria-label={`Tới ${step} ngày`} onClick={() => onChange(addDays(value, step))}>
        <ChevronRight size={18} />
      </button>
      {value !== today() && (
        <button type="button" className="btn btn-ghost" onClick={() => onChange(today())}>
          Hôm nay
        </button>
      )}
    </div>
  )
}
