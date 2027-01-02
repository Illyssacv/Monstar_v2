import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { PetFace } from '../components/PetFace'
import { PetForm } from '../components/PetForm'
import { useAccount } from '../lib/account'
import { api, errorMessage } from '../lib/api'
import { money } from '../lib/format'
import { addDays, describePet, duration, isoDate, lowestPrice, nights, priceFor, showDate, weekday, when } from '../lib/pets'
import { useShop } from '../lib/shop'
import { newTrackingToken } from '../lib/token'
import type { Appointment, Pet, PetDetail, PetService } from '../lib/types'

type Step = 'service' | 'pet' | 'time'
const STEPS: Step[] = ['service', 'pet', 'time']
const DAYS_SHOWN = 14

/** Đặt lịch ba bước. Dịch vụ và bước đang ở nằm trên URL, nên đi đăng nhập rồi quay lại vẫn đúng chỗ, và nút Back lùi một bước. */
export default function BookingPage() {
  const { petServices } = useShop()
  const { account, loading } = useAccount()
  const [params, setParams] = useSearchParams()
  const navigate = useNavigate()
  const service = petServices?.services.find((s) => s.id === Number(params.get('service')))
  const wanted = (params.get('step') ?? 'service') as Step
  const [pet, setPet] = useState<Pet | null>(null)
  const [booked, setBooked] = useState<Appointment | null>(null)
  // Vào thẳng một bước mà thiếu dữ liệu của bước trước thì quay về bước trước
  const step: Step = !service || !account ? 'service' : wanted === 'time' && !pet ? 'pet' : STEPS.includes(wanted) ? wanted : 'service'

  const title = <title>Đặt lịch – Mon Staring</title>
  if (loading || !petServices) {
    return (
      <p className="empty">
        {title}
        Đang tải dịch vụ...
      </p>
    )
  }
  if (petServices.services.length === 0) {
    return (
      <div className="empty">
        {title}
        <h1>Cửa hàng chưa mở dịch vụ</h1>
        <Link to="/" className="btn btn-main">
          Xem sản phẩm
        </Link>
      </div>
    )
  }

  const go = (next: Step, id = service?.id) => setParams({ service: String(id), step: next })

  if (booked) {
    return (
      <div className="booking">
        {title}
        <div className="done-art">
          <PetFace species={booked.species} plain />
        </div>
        <h1>Đã gửi lịch hẹn</h1>
        <p>Cửa hàng xác nhận xong sẽ báo qua email. Bạn cũng xem được ở trang tài khoản.</p>
        <dl className="facts">
          <dt>Bé</dt>
          <dd>{booked.petName}</dd>
          <dt>Dịch vụ</dt>
          <dd>{booked.services.map((s) => s.name).join(', ')}</dd>
          <dt>Thời gian</dt>
          <dd>{when(booked)}</dd>
          <dt>Trả tại quầy</dt>
          <dd>{money(booked.total)}</dd>
        </dl>
        <div className="booking-actions">
          <Link to="/account" className="btn btn-main btn-large">
            Xem lịch hẹn
          </Link>
          <Link to="/" className="btn btn-quiet btn-large">
            Về trang chủ
          </Link>
        </div>
      </div>
    )
  }

  return (
    <div className="booking">
      {title}
      {petServices.bookable && (
        <p className="muted" aria-live="polite">
          Bước {STEPS.indexOf(step) + 1}/3
        </p>
      )}
      {step === 'service' && (
        <>
          <h1>Bé cần làm gì?</h1>
          <div className="choices">
            {petServices.services.map((s) => (
              <button
                key={s.id}
                type="button"
                className="choice"
                aria-pressed={s.id === service?.id}
                disabled={!petServices.bookable}
                onClick={() => setParams({ service: String(s.id) }, { replace: true })}
              >
                <span>
                  <strong>{s.name}</strong>
                  <span className="muted">
                    {s.kind === 'HOTEL' ? 'Tính theo đêm' : `Khoảng ${duration(s.minutes ?? 0)}`}
                  </span>
                </span>
                <span className="price-side">{priceRange(s)}</span>
              </button>
            ))}
          </div>
          <p className="muted">Giá theo cân nặng của bé: dưới 5 kg, 5 tới 15 kg, trên 15 kg.</p>
          {petServices.bookable ? (
            <div className="booking-foot">
              <button
                type="button"
                className="btn btn-main btn-large"
                disabled={!service}
                onClick={() => {
                  if (account) go('pet')
                  else navigate('/login', { state: { from: `/booking?service=${service?.id}&step=pet` } })
                }}
              >
                {!service ? 'Chọn một dịch vụ' : account ? 'Tiếp tục' : 'Đăng nhập để đặt lịch'}
              </button>
            </div>
          ) : (
            <p className="notice">Cửa hàng chưa mở đặt lịch trên web. Bạn gọi cửa hàng để hẹn giờ nhé.</p>
          )}
        </>
      )}
      {step === 'pet' && service && (
        <PetStep
          service={service}
          pet={pet}
          onPick={setPet}
          onBack={() => go('service')}
          onNext={() => go('time')}
        />
      )}
      {step === 'time' && service && pet && <TimeStep service={service} pet={pet} onBack={() => go('pet')} onBooked={setBooked} />}
    </div>
  )
}

function priceRange(s: PetService) {
  const top = Math.max(s.priceSmall, s.priceMedium, s.priceLarge)
  return `${top > lowestPrice(s) ? 'Từ ' : ''}${money(lowestPrice(s))}`
}

interface PetStepProps {
  service: PetService
  pet: Pet | null
  onPick: (pet: Pet) => void
  onBack: () => void
  onNext: () => void
}

function PetStep({ service, pet, onPick, onBack, onNext }: PetStepProps) {
  const { account } = useAccount()
  const [pets, setPets] = useState<Pet[] | null>(null)
  const [adding, setAdding] = useState(false)
  const [error, setError] = useState<string | null>(null)
  useEffect(() => {
    api.get<PetDetail[]>('/shop/account/pets').then(
      (list) => setPets(list.map((x) => x.pet)),
      (err: unknown) => setError(errorMessage(err)),
    )
  }, [])

  const showForm = adding || pets?.length === 0
  const missingContact = pets && pets.length > 0 && (!account?.fullName || !account.phone)
  return (
    <>
      <h1>{showForm ? 'Kể về bé nhà bạn' : 'Đặt cho bé nào?'}</h1>
      {error && (
        <div className="notice notice-error" role="alert">
          {error}
        </div>
      )}
      {!pets && !error && <p className="muted">Đang tải...</p>}
      {showForm ? (
        <PetForm
          onSaved={(saved) => {
            setPets([...(pets ?? []), saved.pet])
            setAdding(false)
            onPick(saved.pet)
          }}
          onCancel={() => (pets?.length ? setAdding(false) : onBack())}
        />
      ) : (
        pets && (
          <div className="choices">
            {pets.map((p) => (
              <button key={p.id} type="button" className="choice" aria-pressed={p.id === pet?.id} onClick={() => onPick(p)}>
                <PetFace species={p.species} />
                <span>
                  <strong>{p.name}</strong>
                  <span className="muted">{describePet(p)}</span>
                </span>
                <span className="price-side">{money(priceFor(service, p.weightKg))}</span>
              </button>
            ))}
            <button type="button" className="choice choice-add" onClick={() => setAdding(true)}>
              Thêm bé khác
            </button>
          </div>
        )
      )}
      {!showForm && pet?.allergies && <p className="notice">Cửa hàng đã biết {pet.name} dị ứng: {pet.allergies}.</p>}
      {missingContact && (
        <p className="notice notice-error">
          <span>
            Bạn cần lưu họ tên và số điện thoại ở <Link to="/account">trang tài khoản</Link> để cửa hàng liên hệ được.
          </span>
        </p>
      )}
      {!showForm && (
        <div className="booking-foot">
          <div className="booking-actions">
            <button type="button" className="btn btn-quiet btn-large" onClick={onBack}>
              Quay lại
            </button>
            <button type="button" className="btn btn-main btn-large" disabled={!pet || Boolean(missingContact)} onClick={onNext}>
              {pet ? 'Chọn thời gian' : 'Chọn một bé'}
            </button>
          </div>
        </div>
      )}
    </>
  )
}

function TimeStep({ service, pet, onBack, onBooked }: { service: PetService; pet: Pet; onBack: () => void; onBooked: (a: Appointment) => void }) {
  const hotel = service.kind === 'HOTEL'
  const today = isoDate(new Date())
  const [date, setDate] = useState(hotel ? addDays(today, 1) : today)
  const [endDate, setEndDate] = useState(addDays(today, 2))
  const [time, setTime] = useState<string | null>(null)
  const [found, setFound] = useState<{ key: string; slots: { time: string; free: boolean }[]; room: boolean } | null>(null)
  const [version, setVersion] = useState(0)
  const [note, setNote] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null) // lỗi lúc đặt
  const [lookupError, setLookupError] = useState<{ key: string; text: string } | null>(null) // lỗi lúc tra giờ, tra phòng
  const attempt = useRef<{ content: string; requestId: string } | null>(null) // lần gửi chưa rõ kết quả

  const stayNights = nights(date, endDate)
  const key = hotel ? `${date}:${endDate}:${version}` : `${date}:${version}`
  const valid = Boolean(date) && (!hotel || stayNights > 0)
  useEffect(() => {
    if (!valid) return
    let stale = false
    const request = hotel
      ? api.get<{ free: boolean }>(`/shop/services/rooms?from=${date}&to=${endDate}`).then((r) => ({ key, slots: [], room: r.free }))
      : api.get<{ time: string; free: boolean }[]>(`/shop/services/${service.id}/slots?date=${date}`).then((slots) => ({ key, slots, room: false }))
    request.then(
      (result) => !stale && setFound(result),
      (err: unknown) => !stale && setLookupError({ key, text: errorMessage(err) }),
    )
    return () => {
      stale = true
    }
  }, [hotel, date, endDate, service.id, key, valid])

  const current = valid && found?.key === key ? found : null
  const problem = error ?? (lookupError?.key === key ? lookupError.text : null)
  const ready = hotel ? Boolean(current?.room) : time !== null
  const total = priceFor(service, pet.weightKg) * (hotel ? stayNights : 1)

  async function book() {
    setBusy(true)
    setError(null)
    const body = { petId: pet.id, serviceIds: [service.id], date, time: hotel ? null : time, endDate: hotel ? endDate : null, note: note.trim() || null }
    // Mạng rớt rồi bấm lại đúng lịch đó: dùng lại mã cũ để không thành hai lịch
    const content = JSON.stringify(body)
    if (attempt.current?.content !== content) attempt.current = { content, requestId: newTrackingToken() }
    try {
      onBooked(await api.post<Appointment>('/shop/account/appointments', { ...body, requestId: attempt.current.requestId }))
    } catch (err) {
      setError(errorMessage(err))
      setTime(null)
      setVersion((v) => v + 1) // giờ vừa có người đặt thì hiện lại cho đúng
      setBusy(false)
    }
  }

  return (
    <>
      <h1>{hotel ? 'Bé ở từ ngày nào?' : 'Khi nào tiện?'}</h1>
      {hotel ? (
        <div className="form pet-form">
          <label>
            Ngày nhận
            <input
              type="date"
              value={date}
              min={today}
              max={addDays(today, 30)}
              onChange={(e) => {
                setDate(e.target.value)
                if (e.target.value && e.target.value >= endDate) setEndDate(addDays(e.target.value, 1))
                setError(null)
              }}
            />
            <small>Nhận bé từ 14:00</small>
          </label>
          <label>
            Ngày trả
            <input
              type="date"
              value={endDate}
              min={date && addDays(date, 1)}
              onChange={(e) => {
                setEndDate(e.target.value)
                setError(null)
              }}
            />
            <small>Đón bé trước 12:00</small>
          </label>
          <p className="wide" role="status">
            {!valid ? 'Ngày trả phải sau ngày nhận.' : !current ? 'Đang xem phòng...' : current.room ? `Còn phòng, ${stayNights} đêm.` : 'Những ngày này đã hết phòng, bạn thử ngày khác nhé.'}
          </p>
        </div>
      ) : (
        <>
          <div className="slots" role="group" aria-label="Ngày">
            {Array.from({ length: DAYS_SHOWN }, (_, i) => addDays(today, i)).map((d) => (
              <button
                key={d}
                type="button"
                aria-pressed={d === date}
                onClick={() => {
                  setDate(d)
                  setTime(null)
                  setError(null)
                }}
              >
                {d === today ? 'Hôm nay' : weekday(d)}
                <small>{showDate(d).slice(0, 5)}</small>
              </button>
            ))}
          </div>
          <div>
            <h2>Giờ bắt đầu</h2>
            {!current && !error && <p className="muted">Đang xem giờ trống...</p>}
            {current && !current.slots.some((s) => s.free) && <p role="status">Ngày này đã hết chỗ, bạn chọn ngày khác nhé.</p>}
            <div className="slots" role="group" aria-label="Giờ bắt đầu">
              {current?.slots.map((s) => (
                <button key={s.time} type="button" aria-pressed={s.time === time} disabled={!s.free} onClick={() => setTime(s.time)}>
                  {Number(s.time.slice(0, 2))}:{s.time.slice(3, 5)}
                  <small>{s.free ? 'Còn chỗ' : 'Hết chỗ'}</small>
                </button>
              ))}
            </div>
          </div>
        </>
      )}
      <div className="form">
        <label>
          Dặn dò (không bắt buộc)
          <input value={note} maxLength={255} onChange={(e) => setNote(e.target.value)} />
        </label>
      </div>
      {problem && (
        <div className="notice notice-error" role="alert">
          {problem}
        </div>
      )}
      <div className="booking-foot">
        <p className="booking-price">
          <span className="muted">
            {service.name} cho {pet.name}, trả tại quầy
          </span>
          <strong className="price">{money(total)}</strong>
        </p>
        <div className="booking-actions">
          <button type="button" className="btn btn-quiet btn-large" onClick={onBack}>
            Quay lại
          </button>
          <button type="button" className="btn btn-main btn-large" disabled={!ready || busy} onClick={book}>
            {busy ? 'Đang gửi...' : ready ? 'Đặt lịch' : hotel ? 'Chọn ngày khác' : 'Chọn một giờ'}
          </button>
        </div>
      </div>
    </>
  )
}
