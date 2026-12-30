import { useRef, useState, type SubmitEvent } from 'react'
import { Link, Navigate } from 'react-router'
import { MyAppointments } from '../components/MyAppointments'
import { MyPets } from '../components/MyPets'
import { OrderList } from '../components/OrderList'
import { cleanPhone, PHONE_PATTERN, useAccount } from '../lib/account'
import { errorMessage } from '../lib/api'
import { useOrders } from '../lib/orders'

const RECENT = 3

export default function AccountPage() {
  const { account, loading, saveProfile, logout, remove } = useAccount()
  const { orders, forget } = useOrders()
  const [state, setState] = useState<{ busy: boolean; saved: boolean; error: string | null }>({ busy: false, saved: false, error: null })
  const dialog = useRef<HTMLDialogElement>(null)

  if (loading) return <p className="empty">Đang tải tài khoản...</p>
  if (!account) return <Navigate to="/login" replace />

  async function submit(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    const form = new FormData(e.currentTarget)
    const text = (name: string) => String(form.get(name)).trim() || null
    setState({ busy: true, saved: false, error: null })
    try {
      await saveProfile({ fullName: text('fullName'), phone: cleanPhone(text('phone') ?? '') || null, address: text('address') })
      setState({ busy: false, saved: true, error: null })
    } catch (err) {
      setState({ busy: false, saved: false, error: errorMessage(err) })
    }
  }

  /** Máy có thể dùng chung, nên thoát thì xóa luôn danh sách đơn trên trình duyệt này. */
  async function leave() {
    await logout()
    forget()
  }

  async function removeAccount() {
    dialog.current?.close()
    try {
      await remove()
      forget()
    } catch (err) {
      setState({ busy: false, saved: false, error: errorMessage(err) })
    }
  }

  return (
    <>
      <title>Tài khoản – Mon Staring</title>
      <div className="page-head">
        <div>
          <h1>Chào {account.fullName?.split(' ').at(-1) ?? 'bạn'}</h1>
          <p className="muted">{account.email}</p>
        </div>
        <button type="button" className="btn btn-quiet" onClick={leave}>
          Đăng xuất
        </button>
      </div>

      <div className="two-col">
        <section className="stack">
          <MyAppointments />
          <MyPets />
          <h2>Đơn gần đây</h2>
          {orders.length === 0 ? (
            <p className="muted">Bạn chưa có đơn nào.</p>
          ) : (
            <>
              <OrderList orders={orders.slice(0, RECENT)} />
              {orders.length > RECENT && <Link to="/orders">Xem cả {orders.length} đơn</Link>}
            </>
          )}
        </section>
        <form key={account.id} className="panel form" onSubmit={submit} onChange={() => setState((s) => ({ ...s, saved: false }))}>
          <h2>Thông tin giao hàng</h2>
          <p className="muted">Điền sẵn mỗi khi bạn đặt hàng.</p>
          <label>
            Họ tên
            <input name="fullName" autoComplete="name" maxLength={100} defaultValue={account.fullName ?? ''} />
          </label>
          <label>
            Số điện thoại
            <input
              name="phone"
              type="tel"
              autoComplete="tel-national"
              pattern={PHONE_PATTERN}
              title="Số điện thoại bắt đầu bằng 0, gồm 10–11 số"
              defaultValue={account.phone ?? ''}
            />
          </label>
          <label>
            Địa chỉ
            <input name="address" autoComplete="street-address" maxLength={255} defaultValue={account.address ?? ''} />
          </label>
          {state.error && (
            <div className="notice notice-error" role="alert">
              {state.error}
            </div>
          )}
          <button type="submit" className="btn btn-main" disabled={state.busy}>
            {state.busy ? 'Đang lưu...' : 'Lưu thông tin'}
          </button>
          <p className="muted" role="status">
            {state.saved && 'Đã lưu.'}
          </p>
        </form>
      </div>

      <p className="muted">
        Không dùng nữa?{' '}
        <button type="button" className="text-btn" onClick={() => dialog.current?.showModal()}>
          Xóa tài khoản
        </button>
      </p>
      <dialog ref={dialog} aria-labelledby="remove-title">
        <h2 id="remove-title">Xóa tài khoản?</h2>
        <p>Email và thông tin giao hàng đã lưu sẽ bị xóa. Đơn đã đặt vẫn được giao, bạn xem lại bằng link của từng đơn. Lịch hẹn đã đặt vẫn giữ, muốn hủy thì hủy trước khi xóa.</p>
        <div className="dialog-actions">
          <button type="button" className="btn btn-quiet" onClick={() => dialog.current?.close()}>
            Giữ lại
          </button>
          <button type="button" className="btn btn-main btn-danger-solid" onClick={removeAccount}>
            Xóa tài khoản
          </button>
        </div>
      </dialog>
    </>
  )
}
