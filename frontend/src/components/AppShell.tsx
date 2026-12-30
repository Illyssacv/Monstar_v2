import { useEffect, useState } from 'react'
import { NavLink, Outlet } from 'react-router'
import { KeyRound, LogOut, Menu, X } from 'lucide-react'
import { connectLive } from '../api/live'
import type { Batch, Leave, OnlineOrder } from '../api/types'
import { useApi } from '../api/useApi'
import { useAuth } from '../auth/AuthContext'
import { ROLE_LABELS } from '../auth/roles'
import { EXPIRY_DAYS } from '../lib/expiry'
import { PasswordForm } from '../pages/ChangePasswordPage'
import { SCREENS } from '../screens'
import { Dialog } from './Dialog'
import { useFeedback } from './FeedbackContext'
import { Logo } from './Logo'
import { ThemeToggle } from './ThemeToggle'

/** Khung chính: sidebar trái phân quyền theo vai trò + nội dung trung tâm. */
export function AppShell() {
  const { user, can, logout } = useAuth()
  const [menuOpen, setMenuOpen] = useState(false)
  const [leaving, setLeaving] = useState(false)
  const [changingPassword, setChangingPassword] = useState(false)
  const feedback = useFeedback()
  const closeMenu = () => setMenuOpen(false)

  useEffect(() => connectLive(), [])
  const pending = useApi<OnlineOrder[]>(can('CASHIER') ? '/online-orders?status=PENDING' : null, { live: ['orders'] })
  const expiring = useApi<Batch[]>(`/inventory/expiring?days=${EXPIRY_DAYS}`, { live: ['products'] })
  const leaves = useApi<Leave[]>(can('MANAGER') ? '/leaves' : null, { live: ['staff'] })
  const badges: Record<string, { count?: number; title: string }> = {
    '/online-orders': { count: pending.data?.length, title: 'đơn chờ xác nhận' },
    '/inventory': { count: expiring.data?.length, title: 'lô hàng hết hạn hoặc sắp hết hạn' },
    '/attendance': { count: leaves.data?.filter((l) => l.status === 'PENDING').length, title: 'đơn nghỉ phép chờ duyệt' },
  }

  if (!user) return null

  return (
    <div className="shell">
      <header className="topbar">
        <button
          type="button"
          className="icon-btn icon-btn-dark"
          aria-label={menuOpen ? 'Đóng menu' : 'Mở menu'}
          aria-expanded={menuOpen}
          aria-controls="sidebar"
          onClick={() => setMenuOpen((open) => !open)}
        >
          {menuOpen ? <X size={20} /> : <Menu size={20} />}
        </button>
        <Brand />
      </header>

      {menuOpen && <div className="scrim" onClick={closeMenu} />}

      <aside id="sidebar" className={`sidebar ${menuOpen ? 'is-open' : ''}`}>
        <Brand />
        <nav className="nav" aria-label="Menu chính">
          {SCREENS.filter((s) => can(s.role)).map(({ path, label, icon: Icon }) => (
            <NavLink key={path} to={path} className="nav-link" onClick={closeMenu}>
              <Icon size={18} aria-hidden="true" />
              {label}
              {Boolean(badges[path]?.count) && (
                <b className="nav-badge" title={`${badges[path]?.count} ${badges[path]?.title}`}>
                  {badges[path]?.count}
                </b>
              )}
            </NavLink>
          ))}
        </nav>
        <div className="user-box">
          <div className="user-row">
            <div>
              <div className="user-name">{user.fullName}</div>
              <div className="user-role">{ROLE_LABELS[user.role]}</div>
            </div>
            <ThemeToggle />
          </div>
          <button type="button" className="btn btn-sidebar" onClick={() => setChangingPassword(true)}>
            <KeyRound size={16} aria-hidden="true" />
            Đổi mật khẩu
          </button>
          <button
            type="button"
            className="btn btn-sidebar"
            disabled={leaving}
            onClick={() => {
              setLeaving(true)
              logout()
            }}
          >
            <LogOut size={16} aria-hidden="true" />
            Đăng xuất
          </button>
        </div>
      </aside>

      <main className="content">
        <Outlet />
      </main>

      {changingPassword && (
        <Dialog title="Đổi mật khẩu" size="small" onClose={() => setChangingPassword(false)}>
          <div className="dialog-body">
            <PasswordForm
              onDone={() => {
                setChangingPassword(false)
                feedback.success('Đã đổi mật khẩu. Các máy khác đã bị đăng xuất.')
              }}
            />
          </div>
        </Dialog>
      )}
    </div>
  )
}

function Brand() {
  return (
    <div className="brand">
      <Logo />
      Mon Staring
    </div>
  )
}
