import { useState } from 'react'
import { api, errorMessage } from '../../api/client'
import type { CoverCandidate, Schedule, ShiftCover } from '../../api/types'
import { useApi } from '../../api/useApi'
import { ROLE_LABELS } from '../../auth/roles'
import { date, localTime, number } from '../../lib/format'
import { DEPARTMENT_LABELS } from '../../lib/labels'
import { DataTable } from '../DataTable'
import { useFeedback } from '../FeedbackContext'
import { LoadError } from '../ui'

/** Các ca bị trống vì người làm được duyệt nghỉ (Manager). Không có ca nào thì không hiện gì. */
export function UncoveredShifts() {
  const covers = useApi<ShiftCover[]>('/schedules/uncovered', { live: ['staff'] })
  if (!covers.data?.length) return <LoadError of={covers} />

  return (
    <section className="stack">
      <h2 className="section-title">Ca cần người thay ({number(covers.data.length)})</h2>
      <LoadError of={covers} />
      <DataTable
        rows={covers.data.map((c) => ({ ...c, id: c.shift.id }))}
        empty=""
        columns={[
          { header: 'Người nghỉ', cell: (c) => <span className="strong">{c.shift.employeeName}</span> },
          { header: 'Ngày', cell: (c) => date(c.shift.workDate), nowrap: true },
          { header: 'Ca', cell: (c) => `${c.shift.shiftName} (${localTime(c.shift.startTime)}–${localTime(c.shift.endTime)})` },
          { header: 'Người thay', cell: (c) => <CoverForm shift={c.shift} candidates={c.candidates} onDone={covers.reload} /> },
        ]}
      />
    </section>
  )
}

function CoverForm({ shift, candidates, onDone }: { shift: Schedule; candidates: CoverCandidate[]; onDone: () => void }) {
  const feedback = useFeedback()
  const suited = candidates.filter((c) => c.suited)
  const others = candidates.filter((c) => !c.suited)
  const [picked, setPicked] = useState<number | null>(null)
  const [busy, setBusy] = useState(false)
  // Người đã chọn có thể vừa nhận ca khác hoặc xin nghỉ, khi đó quay về gợi ý đầu tiên
  const chosen = candidates.find((c) => c.employeeId === picked) ?? suited[0]

  async function assign() {
    if (!chosen) return
    setBusy(true)
    try {
      await api.put(`/schedules/${shift.id}/cover`, { employeeId: chosen.employeeId })
      feedback.success(`${chosen.fullName} sẽ làm thay ${shift.employeeName}`)
    } catch (err) {
      feedback.error(errorMessage(err))
    }
    setBusy(false)
    onDone()
  }

  if (candidates.length === 0) return <span className="text-danger">Không còn ai nhận được ca này</span>
  return (
    <div className="cover">
      <select
        aria-label={`Người thay ${shift.shiftName} ngày ${date(shift.workDate)}`}
        value={chosen?.employeeId ?? ''}
        onChange={(e) => setPicked(Number(e.target.value))}
      >
        {!chosen && (
          <option value="" disabled>
            Chưa có ai phù hợp
          </option>
        )}
        {suited.length > 0 && <optgroup label="Phù hợp">{suited.map(option)}</optgroup>}
        {others.length > 0 && <optgroup label="Khác vai trò, bộ phận hoặc đang xin nghỉ">{others.map(option)}</optgroup>}
      </select>
      <button type="button" className="btn btn-primary btn-small" disabled={!chosen || busy} onClick={assign}>
        Xếp thay
      </button>
      {chosen && <span className="muted small">{describe(chosen)}</span>}
    </div>
  )
}

const option = (c: CoverCandidate) => (
  <option key={c.employeeId} value={c.employeeId}>
    {c.fullName}
  </option>
)

const describe = (c: CoverCandidate) =>
  [
    ROLE_LABELS[c.role],
    ...c.departments.map((d) => DEPARTMENT_LABELS[d]),
    c.otherShifts.length > 0 ? `hôm đó đã có ${c.otherShifts.join(', ')}` : 'hôm đó rảnh',
    `${number(c.weekShifts)} ca trong tuần`,
    ...(c.askingLeave ? ['đang xin nghỉ hôm đó'] : []),
  ].join(' · ')
