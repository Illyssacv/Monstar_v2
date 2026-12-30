import type { ComponentType } from 'react'
import {
  ChartColumn,
  Clock,
  Globe,
  History,
  Inbox,
  IdCard,
  CalendarHeart,
  ClipboardCheck,
  Package,
  PackageCheck,
  PawPrint,
  ReceiptText,
  ShoppingCart,
  Star,
  Tags,
  TicketPercent,
  Users,
  Wallet,
  Warehouse,
  type LucideIcon,
} from 'lucide-react'
import type { Role } from './api/types'
import AttendancePage from './pages/AttendancePage'
import AuditPage from './pages/AuditPage'
import CashShiftPage from './pages/CashShiftPage'
import CategoriesPage from './pages/CategoriesPage'
import CustomersPage from './pages/CustomersPage'
import EmployeesPage from './pages/EmployeesPage'
import InboxPage from './pages/InboxPage'
import InventoryPage from './pages/InventoryPage'
import MyWorkPage from './pages/MyWorkPage'
import OnlineOrdersPage from './pages/OnlineOrdersPage'
import OrdersPage from './pages/OrdersPage'
import PackingPage from './pages/PackingPage'
import PetsPage from './pages/PetsPage'
import PosPage from './pages/PosPage'
import ProductsPage from './pages/ProductsPage'
import ReportsPage from './pages/ReportsPage'
import ReviewsPage from './pages/ReviewsPage'
import ServicesPage from './pages/ServicesPage'
import VouchersPage from './pages/VouchersPage'

interface Screen {
  path: string
  label: string
  /** Quyền tối thiểu. */
  role: Role
  icon: LucideIcon
  page: ComponentType
}

/** Nguồn duy nhất cho menu sidebar, route và quyền tối thiểu (khớp MainShell.java, thêm Lịch dịch vụ, Thú cưng, Việc hôm nay, Đơn online, Đóng gói, Khuyến mãi, Đánh giá, Hộp thư và Nhật ký). */
export const SCREENS: Screen[] = [
  { path: '/products', label: 'Sản phẩm', role: 'ASSISTANT', icon: Package, page: ProductsPage },
  { path: '/categories', label: 'Danh mục', role: 'MANAGER', icon: Tags, page: CategoriesPage },
  { path: '/inventory', label: 'Kho hàng', role: 'ASSISTANT', icon: Warehouse, page: InventoryPage },
  { path: '/pos', label: 'Bán hàng (POS)', role: 'CASHIER', icon: ShoppingCart, page: PosPage },
  { path: '/cash-shift', label: 'Ca thu ngân', role: 'CASHIER', icon: Wallet, page: CashShiftPage },
  { path: '/services', label: 'Lịch dịch vụ', role: 'CASHIER', icon: CalendarHeart, page: ServicesPage },
  { path: '/pets', label: 'Thú cưng', role: 'CASHIER', icon: PawPrint, page: PetsPage },
  { path: '/my-work', label: 'Việc hôm nay', role: 'ASSISTANT', icon: ClipboardCheck, page: MyWorkPage },
  { path: '/online-orders', label: 'Đơn online', role: 'CASHIER', icon: Globe, page: OnlineOrdersPage },
  { path: '/packing', label: 'Đóng gói', role: 'ASSISTANT', icon: PackageCheck, page: PackingPage },
  { path: '/orders', label: 'Hóa đơn', role: 'CASHIER', icon: ReceiptText, page: OrdersPage },
  { path: '/customers', label: 'Khách hàng', role: 'CASHIER', icon: Users, page: CustomersPage },
  { path: '/vouchers', label: 'Khuyến mãi', role: 'MANAGER', icon: TicketPercent, page: VouchersPage },
  { path: '/reviews', label: 'Đánh giá', role: 'MANAGER', icon: Star, page: ReviewsPage },
  { path: '/attendance', label: 'Chấm công & Lịch', role: 'ASSISTANT', icon: Clock, page: AttendancePage },
  { path: '/inbox', label: 'Hộp thư', role: 'ASSISTANT', icon: Inbox, page: InboxPage },
  { path: '/employees', label: 'Nhân viên', role: 'MANAGER', icon: IdCard, page: EmployeesPage },
  { path: '/reports', label: 'Báo cáo', role: 'MANAGER', icon: ChartColumn, page: ReportsPage },
  { path: '/audit', label: 'Nhật ký', role: 'MANAGER', icon: History, page: AuditPage },
]
