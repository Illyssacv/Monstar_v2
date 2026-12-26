import { useState, type SubmitEvent } from 'react'
import { errorMessage } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { Logo } from '../components/Logo'
import { Banner, Field } from '../components/ui'
import { formValues } from '../lib/form'

export default function LoginPage() {
  const { login, expired } = useAuth()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function submit(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    const { username, password } = formValues<{ username: string; password: string }>(e.currentTarget)
    setBusy(true)
    setError(null)
    try {
      await login(username.trim(), password)
    } catch (err) {
      setError(errorMessage(err))
      setBusy(false)
    }
  }

  return (
    <main className="login">
      <title>Đăng nhập – Mon Staring</title>
      <form className="login-card" onSubmit={submit}>
        <div>
          <h1 className="login-title">
            <Logo width={44} />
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
      </form>
    </main>
  )
}
