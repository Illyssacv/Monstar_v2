import { useCallback, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { api, errorMessage } from '../lib/api'
import { money } from '../lib/format'
import { APPOINTMENT_LABELS, canCancel, when } from '../lib/pets'
import { useShop } from '../lib/shop'
import { useAutoRefresh } from '../lib/useAutoRefresh'
import type { Appointment } from '../lib/types'

const OPEN = ['PENDING', 'CONFIRMED', 'DOING']
const RECENT = 3

/** Lịch hẹn của tài khoản: các lịch chưa xong, rồi vài lịch gần đây. */
export function MyAppointments() {
  const { petServices } = useShop()
  const [list, setList] = useState<Appointment[] | null>(null)
  const [cancelling, setCancelling] = useState<Appointment | null>(null)
  const [error, setError] = useState<string | null>(null)
  const dialog = useRef<HTMLDialogElement>(null)
  const load = useCallback(() => api.get<Appointment[]>('/shop/account/appointments').then(setList, () => undefined), [])
  useEffect(() => {
    load()
  }, [load])
  useAutoRefresh(load, 30)

  if (!list || (list.length === 0 && !petServices?.services.length)) return null
  const open = list.filter((a) => OPEN.includes(a.status)).reverse() // sắp tới lên trước
  const past = list.filter((a) => !OPEN.includes(a.status)).slice(0, RECENT)

  async function cancel() {
    dialog.current?.close()
    if (!cancelling) return
    setError(null)
    try {
      await api.post(`/shop/account/appointments/${cancelling.id}/cancel`)
    } catch (err) {
      setError(errorMessage(err))
    }
    load()
  }

  return (
    <>
      <div className="section-head">
        <h2>Lịch hẹn</h2>
        {petServices?.bookable && petServices.services.length > 0 && (
          <Link to="/booking" className="btn btn-main">
            Đặt lịch
          </Link>
        )}
      </div>
      {error && (
        <div className="notice notice-error" role="alert">
          {error}
        </div>
      )}
      {list.length === 0 && <p className="muted">Bạn chưa có lịch hẹn nào.</p>}
      <div className="cards">
        {[...open, ...past].map((a) => (
          <article key={a.id} className="pet-card">
            <div className="pet-card-head">
              <div>
                <h3>
                  {a.petName}, {a.services.map((s) => s.name).join(', ')}
                </h3>
                <span className="muted">
                  {when(a)}, {money(a.total)}
                </span>
              </div>
              <span className={`tag ${a.status === 'DONE' ? 'tag-paid' : OPEN.includes(a.status) ? 'tag-open' : ''}`}>
                {a.roomId && a.status === 'DOING' ? 'Đang ở' : APPOINTMENT_LABELS[a.status]}
              </span>
              {canCancel(a) && (
                <button
                  type="button"
                  className="btn btn-quiet btn-danger"
                  onClick={() => {
                    setCancelling(a)
                    dialog.current?.showModal()
                  }}
                >
                  Hủy lịch
                </button>
              )}
            </div>
            {(a.cancelReason ?? a.resultNote) && <p className="muted">{a.status === 'CANCELLED' ? `Lý do hủy: ${a.cancelReason}` : a.resultNote}</p>}
          </article>
        ))}
      </div>
      <dialog ref={dialog} aria-labelledby="cancel-title">
        <h2 id="cancel-title">Hủy lịch của {cancelling?.petName}?</h2>
        <p>{cancelling && when(cancelling)}. Hủy rồi thì giờ này có thể được người khác đặt.</p>
        <div className="dialog-actions">
          <button type="button" className="btn btn-quiet" onClick={() => dialog.current?.close()}>
            Giữ lịch
          </button>
          <button type="button" className="btn btn-main btn-danger-solid" onClick={cancel}>
            Hủy lịch
          </button>
        </div>
      </dialog>
    </>
  )
}
