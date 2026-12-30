import { useEffect, useRef, useState } from 'react'
import { Link, NavLink, Outlet } from 'react-router'
import { Inbox as InboxIcon, KeyRound, LogOut, Menu, X } from 'lucide-react'
import { connectLive } from '../api/live'
import type { Appointment, Batch, Inbox, Leave, OnlineOrder, PackingOrder, ShiftCover } from '../api/types'
import { useApi } from '../api/useApi'
import { useAuth } from '../auth/AuthContext'
import { ROLE_LABELS } from '../auth/roles'
import { EXPIRY_DAYS } from '../lib/expiry'
import { today } from '../lib/format'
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
  const packing = useApi<PackingOrder[]>('/packing', { live: ['orders'] })
  const expiring = useApi<Batch[]>(`/inventory/expiring?days=${EXPIRY_DAYS}`, { live: ['products'] })
  const visits = useApi<Appointment[]>(can('CASHIER') ? '/appointments/pending' : null, { live: ['services'] })
  const jobs = useApi<Appointment[]>(`/appointments/mine?date=${today()}`, { live: ['services'] })
  const leaves = useApi<Leave[]>(can('MANAGER') ? '/leaves' : null, { live: ['staff'] })
  const uncovered = useApi<ShiftCover[]>(can('MANAGER') ? '/schedules/uncovered' : null, { live: ['staff'] })
  const inbox = useApi<Inbox>('/inbox', { live: ['inbox'] })
  useNewMessageToast(inbox.data)
  const unread = inbox.data ? inbox.data.messages.filter((m) => !m.read).length + (inbox.data.code ? 1 : 0) : 0
  const badges: Record<string, { count?: number; title: string }> = {
    '/online-orders': { count: pending.data?.length, title: 'đơn chờ xác nhận' },
    '/services': { count: visits.data?.length, title: 'lịch hẹn chờ xác nhận' },
    '/my-work': { count: jobs.data?.filter((a) => a.status !== 'DONE').length, title: 'việc chưa xong' },
    '/packing': { count: packing.data?.filter((o) => !o.packedAt).length, title: 'đơn cần đóng gói' },
    '/inventory': { count: expiring.data?.length, title: 'lô hàng hết hạn hoặc sắp hết hạn' },
    '/attendance': {
      count: (leaves.data?.filter((l) => l.status === 'PENDING').length ?? 0) + (uncovered.data?.length ?? 0),
      title: 'đơn nghỉ phép chờ duyệt và ca cần người thay',
    },
    '/inbox': { count: unread, title: 'thư chưa đọc' },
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
        <Link to="/inbox" className="icon-btn icon-btn-dark topbar-inbox" aria-label={`Hộp thư, ${unread} chưa đọc`} onClick={closeMenu}>
          <InboxIcon size={20} aria-hidden="true" />
          {unread > 0 && <b className="nav-badge">{unread}</b>}
        </Link>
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

/** Hiện thông báo khi có thư tới trong lúc đang mở app; thư có sẵn lúc mở thì chỉ tính vào huy hiệu. */
function useNewMessageToast(inbox: Inbox | null) {
  const { info } = useFeedback()
  const lastId = useRef<number | null>(null)
  useEffect(() => {
    if (!inbox) return
    const known = lastId.current
    const fresh = known === null ? [] : inbox.messages.filter((m) => m.id > known && !m.read)
    lastId.current = Math.max(known ?? 0, inbox.messages[0]?.id ?? 0)
    if (fresh.length === 1) info(fresh[0]?.title ?? '')
    else if (fresh.length > 1) info(`Bạn có ${fresh.length} thư mới`)
  }, [inbox, info])
}

function Brand() {
  return (
    <div className="brand">
      <Logo />
      Mon Staring
    </div>
  )
}
