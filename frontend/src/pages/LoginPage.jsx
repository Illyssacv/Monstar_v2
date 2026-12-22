import { useState } from 'react'
import { useAuth } from '../auth/AuthContext'
import { Paw } from '../components/Paw'
import { Banner, Field } from '../components/ui'

export default function LoginPage() {
  const { login, expired } = useAuth()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)

  async function submit(e) {
    e.preventDefault()
    const form = new FormData(e.currentTarget)
    setBusy(true)
    setError(null)
    try {
      await login(form.get('username').trim(), form.get('password'))
    } catch (err) {
      setError(err.message)
      setBusy(false)
    }
  }

  return (
    <main className="login">
      <title>Đăng nhập – Mon Staring</title>
      <form className="login-card" onSubmit={submit}>
        <div>
          <h1 className="login-title">
            <Paw size={26} />
            Mon Staring
          </h1>
          <p className="muted">Hệ thống quản lý Pet Shop</p>
        </div>
        {expired && !error && <Banner>Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.</Banner>}
        <Field label="Tên đăng nhập">
          <input name="username" autoComplete="username" placeholder="Nhập tên đăng nhập" required autoFocus />
        </Field>
        <Field label="Mật khẩu">
          <input
            name="password"
            type="password"
            autoComplete="current-password"
            placeholder="Nhập mật khẩu"
            required
          />
        </Field>
        {error && <Banner tone="error">{error}</Banner>}
        <button type="submit" className="btn btn-primary btn-block" disabled={busy}>
          {busy ? 'Đang đăng nhập...' : 'Đăng nhập'}
        </button>
        {import.meta.env.DEV && (
          <p className="muted small">
            Tài khoản mẫu: manager01 / cashier01 / assistant01 – mật khẩu: 123456
          </p>
        )}
      </form>
    </main>
  )
}
