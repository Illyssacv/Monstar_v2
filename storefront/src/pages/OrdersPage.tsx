import { Link } from 'react-router'
import { OrderList } from '../components/OrderList'
import { useAccount } from '../lib/account'
import { useOrders } from '../lib/orders'

export default function OrdersPage() {
  const { orders } = useOrders()
  const { account, available } = useAccount()
  return (
    <>
      <title>Đơn của tôi – Mon Staring</title>
      <h1>Đơn của tôi</h1>
      {!account && available && (
        <div className="notice">
          <span>Đăng nhập để xem đơn trên mọi thiết bị.</span>
          <Link to="/login" state={{ from: '/orders' }} className="btn btn-quiet">
            Đăng nhập
          </Link>
        </div>
      )}
      {orders.length === 0 ? (
        <div className="empty">
          <p>{account ? 'Tài khoản này chưa có đơn nào.' : 'Chưa có đơn nào đặt trên trình duyệt này.'}</p>
          <Link to="/" className="btn btn-main">
            Chọn sản phẩm
          </Link>
        </div>
      ) : (
        <>
          <OrderList orders={orders} />
          {!account && <p className="muted">Danh sách này chỉ lưu trên trình duyệt bạn đang dùng.</p>}
        </>
      )}
    </>
  )
}
