import {
  ChartColumn,
  Clock,
  Globe,
  History,
  IdCard,
  Package,
  ReceiptText,
  ShoppingCart,
  Tags,
  Users,
  Warehouse,
} from 'lucide-react'
import AttendancePage from './pages/AttendancePage'
import AuditPage from './pages/AuditPage'
import CategoriesPage from './pages/CategoriesPage'
import CustomersPage from './pages/CustomersPage'
import EmployeesPage from './pages/EmployeesPage'
import InventoryPage from './pages/InventoryPage'
import OnlineOrdersPage from './pages/OnlineOrdersPage'
import OrdersPage from './pages/OrdersPage'
import PosPage from './pages/PosPage'
import ProductsPage from './pages/ProductsPage'
import ReportsPage from './pages/ReportsPage'

/** Nguồn duy nhất cho menu sidebar, route và quyền tối thiểu (khớp MainShell.java, thêm Đơn online và Nhật ký). */
export const SCREENS = [
  { path: '/products', label: 'Sản phẩm', role: 'ASSISTANT', icon: Package, page: ProductsPage },
  { path: '/categories', label: 'Danh mục', role: 'MANAGER', icon: Tags, page: CategoriesPage },
  { path: '/inventory', label: 'Kho hàng', role: 'ASSISTANT', icon: Warehouse, page: InventoryPage },
  { path: '/pos', label: 'Bán hàng (POS)', role: 'CASHIER', icon: ShoppingCart, page: PosPage },
  { path: '/online-orders', label: 'Đơn online', role: 'CASHIER', icon: Globe, page: OnlineOrdersPage },
  { path: '/orders', label: 'Hóa đơn', role: 'CASHIER', icon: ReceiptText, page: OrdersPage },
  { path: '/customers', label: 'Khách hàng', role: 'CASHIER', icon: Users, page: CustomersPage },
  { path: '/attendance', label: 'Chấm công & Lịch', role: 'ASSISTANT', icon: Clock, page: AttendancePage },
  { path: '/employees', label: 'Nhân viên', role: 'MANAGER', icon: IdCard, page: EmployeesPage },
  { path: '/reports', label: 'Báo cáo', role: 'MANAGER', icon: ChartColumn, page: ReportsPage },
  { path: '/audit', label: 'Nhật ký', role: 'MANAGER', icon: History, page: AuditPage },
]
