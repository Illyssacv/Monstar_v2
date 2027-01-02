/** Dữ liệu API trả về, khớp các record trong shared/src/main/java/com/monstaring/model. Ngày giờ là chuỗi ISO. */

export type Role = 'ASSISTANT' | 'CASHIER' | 'MANAGER'
export type OrderStatus = 'PENDING' | 'CONFIRMED' | 'SHIPPING' | 'PAID' | 'CANCELLED'
export type PaymentMethod = 'CASH' | 'QR' | 'CARD'
export type EmployeeStatus = 'ACTIVE' | 'INACTIVE'
export type InventoryType = 'IMPORT' | 'EXPORT' | 'ADJUST' | 'SALE'

export interface Session {
  token: string
  employeeId: number
  username: string
  fullName: string
  role: Role
  mustChangePassword: boolean
}

export interface Product {
  id: number
  categoryId: number
  categoryName: string
  name: string
  barcode: string | null
  /** Giá gốc. */
  price: number
  /** Giá giảm đã cài, có thể đã hết hạn. */
  salePrice: number | null
  saleEndsOn: string | null
  /** Giá bán lúc này. */
  sellingPrice: number
  /** Gồm cả hàng đã hết hạn chưa xuất bỏ. */
  stockQuantity: number
  /** Số bán được. */
  sellableQuantity: number
  /** Từ mức này trở xuống là sắp hết hàng. */
  lowStockAt: number
  unit: string
  description: string | null
  imageUrl: string | null
  version: number
}

export interface Category {
  id: number
  name: string
  description: string | null
}

export interface Customer {
  id: number
  fullName: string
  phone: string
  email: string | null
  address: string | null
  loyaltyPoints: number
  /** Tiền hàng đã thực trả, là số dùng để xét hạng. */
  totalSpent: number
  tier: string
}

export interface PointEntry {
  id: number
  at: string
  orderCode: string | null
  change: number
  balance: number
  reason: string
}

export interface CustomerHistory {
  orders: Order[]
  points: PointEntry[]
}

export interface LoyaltyPolicy {
  /** Một điểm đổi được bao nhiêu đồng, 0 là không cho đổi. */
  pointValue: number
  /** Số điểm đổi phải là bội số của số này. */
  redeemStep: number
  /** Từ hạng thấp lên cao. */
  tiers: { name: string; minSpent: number; rate: number }[]
}

export interface Voucher {
  id: number
  code: string
  name: string
  kind: 'PERCENT' | 'AMOUNT'
  value: number
  maxDiscount: number | null
  minOrder: number
  startsOn: string | null
  endsOn: string | null
  maxUses: number | null
  maxUsesPerCustomer: number | null
  active: boolean
  used: number
}

/** Bộ phận: lo việc gì, không cấp thêm quyền. */
export type Department = 'SALES' | 'ONLINE' | 'PACKING' | 'STOCK' | 'DELIVERY' | 'GROOMING'

export interface Employee {
  id: number
  fullName: string
  username: string
  role: Role
  departments: Department[]
  phone: string | null
  email: string | null
  status: EmployeeStatus
  mustChangePassword: boolean
  createdAt: string
}

export interface OrderItem {
  productId: number
  productName: string
  quantity: number
  unitPrice: number
  subtotal: number
  /** Số đã trả lại trong `quantity`. */
  returnedQuantity: number
}

export interface OrderReturn {
  id: number
  createdAt: string
  employeeName: string
  refundAmount: number
  refundMethod: 'CASH' | 'TRANSFER'
  reason: string | null
  items: { productId: number; productName: string; quantity: number }[]
}

export interface Order {
  id: number
  code: string
  customerId: number | null
  customerName: string | null
  employeeId: number
  employeeName: string
  totalAmount: number
  /** Tổng các khoản giảm, gồm cả mã khuyến mãi và điểm. */
  discount: number
  voucherCode: string | null
  voucherDiscount: number
  pointsUsed: number
  pointsDiscount: number
  pointsEarned: number
  shippingFee: number
  /** Không đổi khi khách trả hàng, phần đã hoàn nằm ở `refundedAmount`. */
  finalAmount: number
  refundedAmount: number
  paymentMethod: PaymentMethod
  status: OrderStatus
  note: string | null
  createdAt: string
  online: boolean
  /** Chỉ có khi lấy một hóa đơn, danh sách thì null. */
  items: OrderItem[] | null
  returns: OrderReturn[] | null
  services: ServiceLine[] | null
}

export interface PaymentQr {
  /** Mã hóa đơn, cũng là nội dung chuyển khoản. */
  code: string
  amount: number
  bankName: string
  accountNumber: string
  accountName: string
  /** Ảnh PNG dạng base64. */
  image: string
}

export interface ShopInfo {
  name: string
  address: string
  phone: string
  receiptWidthMm: number
  /** Đã cài tài khoản nhận tiền nên tạo được mã VietQR. */
  qrEnabled: boolean
}

export interface CashShift {
  id: number
  employeeId: number
  employeeName: string
  openedAt: string
  openingCash: number
  cashIn: number
  cashOut: number
  expectedCash: number
  closedAt: string | null
  closedByName: string | null
  countedCash: number | null
  /** Âm là thiếu tiền. */
  difference: number | null
  note: string | null
}

export interface Shipment {
  carrier: string
  phone: string | null
  trackingCode: string | null
  trackingUrl: string | null
}

export interface OrderUpdate {
  message: string
  at: string
}

/** Đơn online trong danh sách. */
export interface OnlineOrder {
  orderId: number
  code: string
  status: OrderStatus
  recipientName: string
  phone: string
  address: string
  note: string | null
  paymentMethod: PaymentMethod
  voucherCode: string | null
  discount: number
  shippingFee: number
  finalAmount: number
  createdAt: string
  expiresAt: string | null
  cancelReason: string | null
  shipment: Shipment | null
  /** Việc hãng vận chuyển báo cần cửa hàng xử lý. */
  attention: string | null
  /** Lúc bộ phận đóng gói gói xong. */
  packedAt: string | null
}

export interface Review {
  id: number
  productId: number
  productName: string
  authorName: string
  rating: number
  comment: string | null
  createdAt: string
  orderCode: string
  hidden: boolean
}

export interface PackingItem {
  productId: number
  name: string
  barcode: string | null
  unit: string
  imageUrl: string | null
  quantity: number
}

/** Đơn đã xác nhận cho người đóng gói, không có thông tin khách. */
export interface PackingOrder {
  orderId: number
  code: string
  confirmedAt: string | null
  packedAt: string | null
  packedByName: string | null
  items: PackingItem[]
}

/** Đơn online khi lấy riêng một đơn. */
export interface OnlineOrderDetail extends OnlineOrder {
  items: OrderItem[]
  updates: OrderUpdate[]
}

export interface CarrierInfo {
  name: string
  autoSync: boolean
}

export interface InventoryTransaction {
  id: number
  productId: number
  productName: string
  employeeId: number
  employeeName: string
  type: InventoryType
  quantity: number
  note: string | null
  createdAt: string
}

export interface Supplier {
  id: number
  name: string
  phone: string | null
  address: string | null
  note: string | null
}

export interface Batch {
  id: number
  productId: number
  productName: string
  unit: string
  code: string | null
  /** Ngày cuối còn dùng được. */
  expiresOn: string | null
  /** null: không rõ, hoặc người xem không phải quản lý. */
  unitCost: number | null
  /** Số lượng lúc nhập. */
  quantity: number
  remaining: number
  receiptCode: string | null
  supplierName: string | null
  createdAt: string
}

export interface Receipt {
  id: number
  code: string
  supplierId: number | null
  supplierName: string | null
  employeeName: string
  totalCost: number
  itemCount: number
  note: string | null
  createdAt: string
  cancelledAt: string | null
  /** Chỉ có khi lấy một phiếu. */
  items: Batch[] | null
}

export interface ProfitTotals {
  quantity: number
  /** Tiền hàng thực thu, không gồm phí giao. */
  revenue: number
  cost: number
  profit: number
  /** Số món bán ra không rõ giá nhập, không tính vào `profit`. */
  unknownQuantity: number
}

export interface ProfitReport {
  summary: ProfitTotals
  byDay: { date: string; totals: ProfitTotals }[]
  byProduct: { productId: number; name: string; totals: ProfitTotals }[]
}

export interface Attendance {
  id: number
  employeeId: number
  employeeName: string
  workDate: string
  checkIn: string | null
  checkOut: string | null
  /** Có khi quản lý đã sửa hoặc ghi tay. */
  editReason: string | null
}

export interface StaffToday {
  employeeId: number
  fullName: string
  /** Email nhận thêm mã, đã che bớt; null nếu không gửi qua email. */
  contact: string | null
  checkIn: string | null
  checkOut: string | null
}

export type InboxKind = 'ORDER' | 'LEAVE' | 'SCHEDULE' | 'ATTENDANCE' | 'CASH' | 'REPORT' | 'NOTICE' | 'PACKING' | 'STOCK' | 'REVIEW' | 'SERVICE'

export interface InboxMessage {
  id: number
  kind: InboxKind
  title: string
  body: string | null
  /** Đường dẫn màn hình liên quan. */
  link: string | null
  /** Quản lý viết thông báo; null là thư tự động. */
  sender: string | null
  createdAt: string
  read: boolean
}

export interface Inbox {
  /** Mã vào ca còn dùng được của chính mình. */
  code: { value: string; expiresAt: string } | null
  messages: InboxMessage[]
}

export type LeaveStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED'

export interface Leave {
  id: number
  employeeId: number
  employeeName: string
  startDate: string
  endDate: string
  reason: string | null
  status: LeaveStatus
  decidedByName: string | null
  decisionNote: string | null
  /** Số ca đã phân trong những ngày xin nghỉ. */
  scheduledShifts: number
  createdAt: string
}

/** Thời lượng tính bằng phút. */
export interface TimesheetDay {
  date: string
  shifts: string[]
  checkIn: string | null
  checkOut: string | null
  workedMinutes: number
  /** Giờ làm của ngày không có lịch. */
  outsideMinutes: number
  lateMinutes: number
  earlyMinutes: number
  missingCheckOut: boolean
  absentShifts: number
  onLeave: boolean
  editReason: string | null
}

export interface Timesheet {
  employeeId: number
  employeeName: string
  workDays: number
  workedMinutes: number
  outsideMinutes: number
  lateCount: number
  lateMinutes: number
  earlyCount: number
  earlyMinutes: number
  missingCheckOuts: number
  absentShifts: number
  leaveDays: number
  days: TimesheetDay[]
}

export interface ShiftType {
  id: number
  name: string
  startTime: string
  endTime: string
}

/** Người có thể thay ca. `suited`: đủ quyền, cùng bộ phận và không xin nghỉ hôm đó. */
export interface CoverCandidate {
  employeeId: number
  fullName: string
  role: Role
  departments: Department[]
  suited: boolean
  otherShifts: string[]
  weekShifts: number
  askingLeave: boolean
}

/** Ca của người được duyệt nghỉ, chưa có ai thay. */
export interface ShiftCover {
  shift: Schedule
  candidates: CoverCandidate[]
}

export interface Schedule {
  id: number
  employeeId: number
  employeeName: string
  shiftTypeId: number
  shiftName: string
  startTime: string
  endTime: string
  workDate: string
}

export interface AuditEntry {
  at: string
  username: string
  action: string
  target: string
  detail: string | null
}

export interface DailyRevenue {
  date: string
  orderCount: number
  revenue: number
}

export interface SalesReport {
  from: string
  to: string
  summary: { orderCount: number; revenue: number; averageOrder: number }
  byDay: DailyRevenue[]
  topProducts: { productId: number; name: string; quantity: number; revenue: number }[]
  /** Dịch vụ thú cưng, đã trừ phần giảm giá của hóa đơn. */
  services: { serviceId: number; name: string; quantity: number; revenue: number }[]
}

// ---------- Thú cưng và dịch vụ ----------

export type Species = 'DOG' | 'CAT' | 'OTHER'

export interface PetFood {
  productId: number
  productName: string
  /** Bao nhiêu ngày thì ăn hết. */
  days: number
  remind: boolean
  lastBought: string | null
  nextOn: string | null
}

export interface Pet {
  id: number
  customerId: number | null
  ownerName: string | null
  ownerPhone: string | null
  name: string
  species: Species
  breed: string | null
  sex: 'MALE' | 'FEMALE' | null
  birthDate: string | null
  weightKg: number
  neutered: boolean | null
  allergies: string | null
  /** Tính cách, lưu ý; khách không thấy. */
  staffNote: string | null
  remindVaccine: boolean
  food: PetFood | null
  /** Số mũi tiêm quá hạn hoặc còn dưới 14 ngày. */
  dueCount: number
}

export interface Vaccination {
  id: number
  name: string
  givenOn: string
  nextOn: string | null
  /** Mũi mới nhất của loại này. */
  latest: boolean
}

export interface PetDetail {
  pet: Pet
  vaccinations: Vaccination[]
  history: Appointment[]
  hasEmail: boolean
  /** Số ngày trung bình giữa các lần mua, null khi chưa đủ dữ liệu. */
  suggestedDays: number | null
}

export interface PetService {
  id: number
  name: string
  /** GROOM làm theo giờ, HOTEL tính theo đêm. */
  kind: 'GROOM' | 'HOTEL'
  minutes: number | null
  /** Dưới 5 kg. */
  priceSmall: number
  /** 5 tới 15 kg. */
  priceMedium: number
  /** Trên 15 kg. */
  priceLarge: number
  online: boolean
}

export interface HotelRoom {
  id: number
  name: string
}

export interface ServiceLine {
  serviceId: number
  appointmentId: number | null
  name: string
  petName: string | null
  quantity: number
  unitPrice: number
  subtotal: number
}

export type AppointmentStatus = 'PENDING' | 'CONFIRMED' | 'DOING' | 'DONE' | 'CANCELLED'

/** Lịch theo giờ có `employeeId`, lịch khách sạn có `roomId`. */
export interface Appointment {
  id: number
  petId: number
  petName: string
  species: Species
  breed: string | null
  weightKg: number
  allergies: string | null
  staffNote: string | null
  customerId: number | null
  ownerName: string | null
  ownerPhone: string | null
  employeeId: number | null
  employeeName: string | null
  roomId: number | null
  roomName: string | null
  startsAt: string
  endsAt: string
  status: AppointmentStatus
  /** Khách tự đặt trên web. */
  online: boolean
  note: string | null
  resultNote: string | null
  cancelReason: string | null
  orderCode: string | null
  services: ServiceLine[]
  total: number
}

export interface Groomer {
  employeeId: number
  fullName: string
  onLeave: boolean
  /** Các khoảng giờ có ca làm. */
  hours: { from: string; to: string }[]
}

export interface ServiceDay {
  opens: string
  closes: string
  groomers: Groomer[]
  appointments: Appointment[]
}
