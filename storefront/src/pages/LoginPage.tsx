import { useEffect, useRef, useState, type SubmitEvent } from 'react'
import { Navigate, useLocation } from 'react-router'
import { useAccount } from '../lib/account'
import { errorMessage } from '../lib/api'

const RESEND_SECONDS = 30

/** Đăng nhập bằng mã gửi qua email; email mới thì tự có tài khoản. */
export default function LoginPage() {
  const { account, loading, available, sendCode, login } = useAccount()
  const from = (useLocation().state as { from?: string } | null)?.from ?? '/account'
  const [email, setEmail] = useState('')
  const [minutes, setMinutes] = useState<number | null>(null) // khác null: đã gửi mã
  const [code, setCode] = useState('')
  const [wait, setWait] = useState(0)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const codeInput = useRef<HTMLInputElement>(null)

  useEffect(() => {
    if (minutes !== null) codeInput.current?.focus()
  }, [minutes])
  useEffect(() => {
    if (wait <= 0) return
    const timer = setTimeout(() => setWait(wait - 1), 1000)
    return () => clearTimeout(timer)
  }, [wait])

  if (account) return <Navigate to={from} replace />
  if (loading) return <p className="empty">Đang tải...</p>

  async function run(work: () => Promise<void>) {
    if (busy) return
    setBusy(true)
    setError(null)
    try {
      await work()
    } catch (err) {
      setError(errorMessage(err))
    }
    setBusy(false)
  }

  const send = () =>
    run(async () => {
      const sent = await sendCode(email.trim())
      setMinutes(sent.minutes)
      setCode('')
      setWait(RESEND_SECONDS)
    })
  const enter = (value: string) =>
    run(async () => {
      try {
        await login(email.trim(), value)
      } catch (err) {
        setCode('')
        codeInput.current?.focus()
        throw err
      }
    })

  function submit(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    if (minutes === null) send()
    else enter(code)
  }

  return (
    <div className="narrow">
      <title>Đăng nhập – Mon Staring</title>
      <h1>Đăng nhập</h1>
      <p className="muted">
        Xem đơn trên mọi thiết bị và không phải nhập lại địa chỉ. Không cần mật khẩu, chưa có tài khoản thì hệ thống tự tạo.
      </p>
      {!available && <p className="notice">Cửa hàng chưa mở đăng nhập. Bạn vẫn đặt hàng được bình thường.</p>}
      <form className="panel form" onSubmit={submit}>
        <label>
          Email
          <input
            type="email"
            autoComplete="email"
            maxLength={100}
            required
            readOnly={minutes !== null}
            value={email}
            onChange={(e) => setEmail(e.target.value)}
          />
        </label>
        {minutes !== null && (
          <label>
            Mã 6 số
            <input
              ref={codeInput}
              className="code-input"
              inputMode="numeric"
              autoComplete="one-time-code"
              pattern="[0-9]{6}"
              title="Mã gồm 6 chữ số"
              required
              value={code}
              onChange={(e) => {
                const digits = e.target.value.replace(/\D/g, '').slice(0, 6)
                setCode(digits)
                if (digits.length === 6) enter(digits)
              }}
            />
            <small>
              Đã gửi mã tới {email.trim()}, dùng được trong {minutes} phút. Không thấy thì bạn xem thử mục thư rác.
            </small>
          </label>
        )}
        {error && (
          <div className="notice notice-error" role="alert">
            {error}
          </div>
        )}
        <button type="submit" className="btn btn-main btn-large" disabled={busy || !available}>
          {busy ? 'Đang gửi...' : minutes === null ? 'Gửi mã' : 'Đăng nhập'}
        </button>
        {minutes !== null && (
          <div className="form-links">
            <button type="button" className="text-btn" disabled={busy || wait > 0} onClick={send}>
              {wait > 0 ? `Gửi lại mã sau ${wait} giây` : 'Gửi lại mã'}
            </button>
            <button
              type="button"
              className="text-btn"
              onClick={() => {
                setMinutes(null)
                setError(null)
              }}
            >
              Đổi email
            </button>
          </div>
        )}
      </form>
    </div>
  )
}
