import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { Plus } from 'lucide-react'
import { qs } from '../api/client'
import type { Appointment, HotelRoom, ServiceDay } from '../api/types'
import { useApi } from '../api/useApi'
import { useFeedback } from '../components/FeedbackContext'
import { AppointmentDialog, type Draft } from '../components/pets/AppointmentDialog'
import { AppointmentPanel } from '../components/pets/AppointmentPanel'
import { DayCalendar } from '../components/pets/DayCalendar'
import { DayNav } from '../components/pets/DayNav'
import { HotelCalendar } from '../components/pets/HotelCalendar'
import { ServiceCatalog } from '../components/pets/ServiceCatalog'
import { Banner, Card, LoadError, PageHeader } from '../components/ui'
import { clock, date as showDate, number, today } from '../lib/format'
import { addDays, dayOf, serviceNames } from '../lib/pets'

const TABS = { day: 'Theo giờ', hotel: 'Khách sạn', prices: 'Bảng giá' }
type Tab = keyof typeof TABS
const HOTEL_DAYS = 14

/** Lịch dịch vụ, khách sạn thú cưng và bảng giá (Cashier+). */
export default function ServicesPage() {
  const feedback = useFeedback()
  const [params, setParams] = useSearchParams()
  const wanted = params.get('tab') ?? 'day'
  const tab: Tab = wanted in TABS ? (wanted as Tab) : 'day'
  const day = params.get('date') ?? today()
  const [selectedId, setSelectedId] = useState<number | null>(null)
  const [draft, setDraft] = useState<Draft | null>(null)

  const board = useApi<ServiceDay>(tab === 'day' ? '/appointments/day' + qs({ date: day }) : null, { live: ['services', 'staff'] })
  const hotel = useApi<{ rooms: HotelRoom[]; stays: Appointment[] }>(
    tab === 'hotel' ? '/appointments/hotel' + qs({ from: day, to: addDays(day, HOTEL_DAYS - 1) }) : null,
    { live: ['services'] },
  )
  const pending = useApi<Appointment[]>('/appointments/pending', { live: ['services'] })
  const selected = useApi<Appointment>(selectedId ? `/appointments/${selectedId}` : null, { live: ['services'] })

  const go = (next: { tab?: Tab; date?: string }) => setParams({ tab: next.tab ?? tab, date: next.date ?? day }, { replace: true })
  const reload = () => {
    board.reload()
    hotel.reload()
    pending.reload()
    selected.reload()
  }

  function show(a: Appointment) {
    go({ tab: a.roomId ? 'hotel' : 'day', date: dayOf(a.startsAt) })
    setSelectedId(a.id)
  }

  return (
    <>
      <PageHeader title="Lịch dịch vụ">
        {tab !== 'prices' && (
          <button type="button" className="btn btn-primary" onClick={() => setDraft({ kind: tab === 'hotel' ? 'HOTEL' : 'GROOM', date: day < today() ? today() : day })}>
            <Plus size={16} aria-hidden="true" />
            Đặt lịch
          </button>
        )}
      </PageHeader>
      <div className="toolbar service-bar">
        <div className="segmented tabs" role="radiogroup" aria-label="Kiểu xem">
          {(Object.keys(TABS) as Tab[]).map((t) => (
            <label key={t}>
              <input
                type="radio"
                name="tab"
                checked={tab === t}
                onChange={() => {
                  setSelectedId(null)
                  go({ tab: t })
                }}
              />
              <span>{TABS[t]}</span>
            </label>
          ))}
        </div>
        {tab !== 'prices' && <DayNav value={day} step={tab === 'hotel' ? 7 : 1} onChange={(d) => go({ date: d })} />}
      </div>

      {tab === 'prices' ? (
        <ServiceCatalog />
      ) : (
        <div className="split">
          <div className="grow stack">
            {tab === 'day' && (
              <>
                <LoadError of={board} />
                <Legend />
                {board.data?.groomers.length === 0 ? (
                  <Banner>Chưa có ai thuộc bộ phận Chăm sóc thú cưng. Quản lý đặt bộ phận ở màn hình Nhân viên để nhận lịch.</Banner>
                ) : (
                  board.data && (
                    <DayCalendar
                      day={board.data}
                      selectedId={selectedId}
                      onSelect={(a) => setSelectedId(a.id)}
                      onBook={(time, employeeId) => day >= today() && setDraft({ kind: 'GROOM', date: day, time, employeeId })}
                    />
                  )
                )}
              </>
            )}
            {tab === 'hotel' && (
              <>
                <LoadError of={hotel} />
                <Legend hotel />
                {hotel.data?.rooms.length === 0 && hotel.data.stays.length === 0 ? (
                  <Banner>Chưa có phòng nào. Quản lý thêm phòng ở tab Bảng giá.</Banner>
                ) : (
                  hotel.data && (
                    <HotelCalendar
                      {...hotel.data}
                      from={day}
                      days={HOTEL_DAYS}
                      selectedId={selectedId}
                      onSelect={(a) => setSelectedId(a.id)}
                      onBook={(d, roomId) => d >= today() && setDraft({ kind: 'HOTEL', date: d, roomId })}
                    />
                  )
                )}
              </>
            )}
          </div>
          <div className="side side-stack">
            {pending.data && pending.data.length > 0 && (
              <Card title={`Chờ xác nhận (${number(pending.data.length)})`}>
                <ul className="pending-visits">
                  {pending.data.map((a) => (
                    <li key={a.id}>
                      <button type="button" onClick={() => show(a)}>
                        <strong>{a.petName}</strong>
                        <span className="muted">
                          {a.roomId ? 'Từ' : clock(a.startsAt)} {showDate(dayOf(a.startsAt))}, {serviceNames(a)}
                        </span>
                      </button>
                    </li>
                  ))}
                </ul>
              </Card>
            )}
            <LoadError of={selected} />
            {selectedId && selected.data ? (
              <AppointmentPanel
                key={selected.data.id}
                appointment={selected.data}
                onChanged={reload}
                onEdit={() => selected.data && setDraft({ kind: selected.data.roomId ? 'HOTEL' : 'GROOM', date: day, old: selected.data })}
              />
            ) : (
              <Card>
                <p className="muted">Chọn một lịch để xem chi tiết, hoặc bấm vào chỗ trống để đặt lịch.</p>
              </Card>
            )}
          </div>
        </div>
      )}

      {draft && (
        <AppointmentDialog
          draft={draft}
          onClose={() => setDraft(null)}
          onSaved={(saved) => {
            setDraft(null)
            feedback.success(draft.old ? `Đã đổi lịch của ${saved.petName}` : `Đã đặt lịch cho ${saved.petName}`)
            show(saved)
            reload()
          }}
        />
      )}
    </>
  )
}

function Legend({ hotel = false }: { hotel?: boolean }) {
  return (
    <ul className="legend">
      {[
        ['pending', 'Chờ xác nhận'],
        ['confirmed', 'Đã xác nhận'],
        ['doing', hotel ? 'Đang ở' : 'Đang làm'],
        ['done', 'Xong'],
      ].map(([status, label]) => (
        <li key={status}>
          <i className={`visit-${status}`} />
          {label}
        </li>
      ))}
    </ul>
  )
}
