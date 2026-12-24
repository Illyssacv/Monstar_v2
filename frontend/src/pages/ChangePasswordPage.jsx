import { useState } from 'react'
import { api } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { Paw } from '../components/Paw'
import { Banner, Field } from '../components/ui'

/** Bắt buộc ở lần đăng nhập đầu hoặc sau khi quản lý đặt lại mật khẩu. */
export default function ChangePasswordPage() {
  const { logout, passwordChanged } = useAuth()
  return (
    <main className="login">
      <title>Đổi mật khẩu – Mon Staring</title>
      <div className="login-card">
        <div>
          <h1 className="login-title">
            <Paw size={26} />
            Đổi mật khẩu
          </h1>
          <p className="muted">Mật khẩu hiện tại chỉ là tạm thời. Bạn đặt mật khẩu riêng để bắt đầu dùng.</p>
        </div>
        <PasswordForm onDone={passwordChanged} />
        <button type="button" className="link" onClick={logout}>
          Đăng xuất
        </button>
      </div>
    </main>
  )
}

export function PasswordForm({ onDone }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)

  async function submit(e) {
    e.preventDefault()
    const v = Object.fromEntries(new FormData(e.currentTarget))
    if (v.newPassword !== v.repeat) return setError('Hai lần nhập mật khẩu mới không giống nhau')
    setBusy(true)
    setError(null)
    try {
      await api.post('/auth/password', { currentPassword: v.currentPassword, newPassword: v.newPassword })
      onDone()
    } catch (err) {
      setError(err.message)
      setBusy(false)
    }
  }

  return (
    <form className="stack" onSubmit={submit}>
      <Field label="Mật khẩu hiện tại">
        <input name="currentPassword" type="password" autoComplete="current-password" required autoFocus />
      </Field>
      <Field label="Mật khẩu mới" hint="Tối thiểu 8 ký tự">
        <input name="newPassword" type="password" autoComplete="new-password" minLength={8} required />
      </Field>
      <Field label="Nhập lại mật khẩu mới">
        <input name="repeat" type="password" autoComplete="new-password" minLength={8} required />
      </Field>
      {error && <Banner tone="error">{error}</Banner>}
      <button type="submit" className="btn btn-primary btn-block" disabled={busy}>
        {busy ? 'Đang lưu...' : 'Đổi mật khẩu'}
      </button>
    </form>
  )
}
