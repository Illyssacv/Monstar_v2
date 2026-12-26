import { useState, type SubmitEvent } from 'react'
import { api, errorMessage } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { Logo } from '../components/Logo'
import { Banner, Field } from '../components/ui'
import { formValues } from '../lib/form'

/** Bắt buộc ở lần đăng nhập đầu hoặc sau khi quản lý đặt lại mật khẩu. */
export default function ChangePasswordPage() {
  const { logout, passwordChanged } = useAuth()
  return (
    <main className="login">
      <title>Đổi mật khẩu – Mon Staring</title>
      <div className="login-card">
        <div>
          <h1 className="login-title">
            <Logo width={44} />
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

export function PasswordForm({ onDone }: { onDone: () => void }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function submit(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    const v = formValues<Record<'currentPassword' | 'newPassword' | 'repeat', string>>(e.currentTarget)
    if (v.newPassword !== v.repeat) {
      setError('Hai lần nhập mật khẩu mới không giống nhau')
      return
    }
    setBusy(true)
    setError(null)
    try {
      await api.post('/auth/password', { currentPassword: v.currentPassword, newPassword: v.newPassword })
      onDone()
    } catch (err) {
      setError(errorMessage(err))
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
