import { useEffect } from 'react'
import { Link, Outlet, useLocation, useNavigate, useSearchParams } from 'react-router'
import { CalendarHeart, ReceiptText, Search, ShoppingBasket, UserRound } from 'lucide-react'
import { useAccount } from '../lib/account'
import { useOrders } from '../lib/orders'
import { useShop } from '../lib/shop'
import { Logo } from './Logo'
import { ThemeToggle } from './ThemeToggle'

export function Layout() {
  const { count, error, reload, petServices } = useShop()
  const { unseen } = useOrders()
  const { account, available } = useAccount()
  const { pathname } = useLocation()

  useEffect(() => {
    window.scrollTo(0, 0) // không return: trình duyệt mới trả về Promise
  }, [pathname])

  return (
    <>
      <header className="header">
        <div className="wrap header-row">
          <Link to="/" className="brand">
            <Logo />
            Mon Staring
          </Link>
          <SearchBox />
          {petServices && petServices.services.length > 0 && (
            <Link to="/booking" className="header-link header-book">
              <CalendarHeart size={20} aria-hidden="true" />
              <span>Đặt lịch</span>
            </Link>
          )}
          <Link
            to="/orders"
            className="header-link header-count"
            aria-label={unseen ? `Đơn của tôi, ${unseen} đơn vừa thay đổi` : 'Đơn của tôi'}
          >
            <ReceiptText size={20} aria-hidden="true" />
            <span>Đơn của tôi</span>
            {unseen > 0 && <b>{unseen}</b>}
          </Link>
          <Link to="/cart" className="header-link header-count header-cart" aria-label={`Giỏ hàng, ${count} sản phẩm`}>
            <ShoppingBasket size={20} aria-hidden="true" />
            <span>Giỏ hàng</span>
            {count > 0 && <b>{count}</b>}
          </Link>
          {(account || available) && (
            <Link to={account ? '/account' : '/login'} className="header-link" aria-label={account ? 'Tài khoản' : 'Đăng nhập'}>
              <UserRound size={20} aria-hidden="true" />
              <span>{account ? 'Tài khoản' : 'Đăng nhập'}</span>
            </Link>
          )}
          <ThemeToggle />
        </div>
      </header>

      <main className="wrap main">
        {error && (
          <div className="notice notice-error" role="alert">
            {error}
            <button type="button" className="btn btn-quiet" onClick={reload}>
              Thử lại
            </button>
          </div>
        )}
        <Outlet />
      </main>

      <footer className="footer">
        <div className="wrap">
          <strong>Mon Staring</strong>
          <span>Đặt trên web, cửa hàng gọi xác nhận trước khi giao.</span>
        </div>
      </footer>
    </>
  )
}

/** Từ khóa nằm trên URL (?q=) nên chia sẻ và bấm Back được. */
function SearchBox() {
  const [params] = useSearchParams()
  const { pathname } = useLocation()
  const navigate = useNavigate()
  const q = pathname === '/' ? (params.get('q') ?? '') : ''

  function search(value: string) {
    const next = new URLSearchParams(pathname === '/' ? params : undefined)
    if (value) next.set('q', value)
    else next.delete('q')
    navigate({ pathname: '/', search: next.toString() }, { replace: pathname === '/' })
  }

  return (
    <label className="search">
      <Search size={18} aria-hidden="true" />
      <input
        type="search"
        aria-label="Tìm sản phẩm"
        placeholder="Tìm hạt, pate, đồ chơi..."
        value={q}
        onChange={(e) => search(e.target.value)}
      />
    </label>
  )
}
