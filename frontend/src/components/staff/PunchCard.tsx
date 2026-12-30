import { useState, type SubmitEvent } from 'react'
import { api, errorMessage } from '../../api/client'
import type { Attendance, StaffToday } from '../../api/types'
import { useApi } from '../../api/useApi'
import { useAuth } from '../../auth/AuthContext'
import { clock } from '../../lib/format'
import { Banner, Card, Field, LoadError, type Tone } from '../ui'

/** Vào ca bằng mã gửi vào hộp thư và email. Chọn được người khác vì cửa hàng hay dùng chung một máy. */
export function PunchCard({ onPunched }: { onPunched: () => void }) {
  const me = useAuth().user?.employeeId
  const staff = useApi<StaffToday[]>('/attendance/today')
  const [picked, setPicked] = useState<number | null>(null)
  const [code, setCode] = useState('')
  const [sent, setSent] = useState(false)
  const [result, setResult] = useState<{ tone: Tone; text: string } | null>(null)
  const [busy, setBusy] = useState(false)

  const person = staff.data?.find((s) => s.employeeId === (picked ?? me))
  const working = Boolean(person?.checkIn && !person.checkOut)
  const done = Boolean(person?.checkOut)
  const needsCode = !working || person?.employeeId !== me // tự ra ca bằng tài khoản của mình thì không cần mã

  function pick(id: number) {
    setPicked(id)
    setCode('')
    setSent(false)
    setResult(null)
  }

  async function run(work: () => Promise<void>) {
    setBusy(true)
    setResult(null)
    try {
      await work()
    } catch (err) {
      setResult({ tone: 'error', text: errorMessage(err) })
    }
    setBusy(false)
  }

  const sendCode = () =>
    run(async () => {
      const { email, emailFailed, minutes } = await api.post<{ email: string | null; emailFailed: boolean; minutes: number }>(
        '/attendance/code',
        { employeeId: person?.employeeId },
      )
      setSent(true)
      setCode('')
      setResult({
        tone: 'info',
        text:
          `Đã gửi mã vào Hộp thư của ${person?.fullName}${email ? ` và ${email}` : ''}, dùng được trong ${minutes} phút.` +
          (emailFailed ? ' Không gửi được email.' : ''),
      })
    })

  function punch(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    if (!person) return
    run(async () => {
      const a = await api.post<Attendance>('/attendance/punch', {
        employeeId: person.employeeId,
        action: working ? 'CHECK_OUT' : 'CHECK_IN',
        code: needsCode ? code : null,
      })
      setSent(false)
      setCode('')
      setResult({
        tone: 'success',
        text: working ? `${a.employeeName} ra ca lúc ${clock(a.checkOut)}` : `${a.employeeName} vào ca lúc ${clock(a.checkIn)}`,
      })
      staff.reload()
      onPunched()
    })
  }

  return (
    <Card title="Vào ca, ra ca">
      <LoadError of={staff} />
      <form className="stack" onSubmit={punch}>
        <div className="form-grid">
          <Field label="Nhân viên" hint={person && `Mã gửi vào Hộp thư${person.contact ? ` và ${person.contact}` : ' của nhân viên này'}`}>
            <select value={person?.employeeId ?? ''} onChange={(e) => pick(Number(e.target.value))}>
              {staff.data?.map((s) => (
                <option key={s.employeeId} value={s.employeeId}>
                  {s.fullName}
                </option>
              ))}
            </select>
          </Field>
          {person && needsCode && !done && (
            <Field label="Mã 6 số">
              <input
                inputMode="numeric"
                autoComplete="one-time-code"
                pattern="\s*(\d\s*){6}"
                title="Mã gồm 6 chữ số"
                placeholder={sent ? 'Nhập mã vừa nhận' : 'Bấm Gửi mã trước'}
                required
                value={code}
                onChange={(e) => setCode(e.target.value)}
              />
            </Field>
          )}
        </div>
        {done && person && (
          <p className="muted">
            {person.fullName} đã vào ca {clock(person.checkIn)}, ra ca {clock(person.checkOut)} hôm nay.
          </p>
        )}
        {working && person && (
          <p className="muted">
            {person.fullName} đang trong ca từ {clock(person.checkIn)}.
          </p>
        )}
        {result && <Banner tone={result.tone}>{result.text}</Banner>}
        {person && !done && (
          <div className="actions">
            {needsCode && (
              <button type="button" className={`btn ${sent ? 'btn-ghost' : 'btn-primary'}`} disabled={busy} onClick={sendCode}>
                {sent ? 'Gửi lại mã' : 'Gửi mã'}
              </button>
            )}
            {(sent || !needsCode) && (
              <button type="submit" className="btn btn-primary" disabled={busy}>
                {working ? 'Ra ca' : 'Vào ca'}
              </button>
            )}
          </div>
        )}
      </form>
    </Card>
  )
}
