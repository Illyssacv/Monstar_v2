// Thứ bậc giống com.monstaring.model.Role: MANAGER ⊇ CASHIER ⊇ ASSISTANT
const LEVEL = { ASSISTANT: 1, CASHIER: 2, MANAGER: 3 }

export const ROLE_LABELS = { ASSISTANT: 'Phụ việc', CASHIER: 'Thu ngân', MANAGER: 'Quản lý' }

export const hasRole = (role, required) => (LEVEL[role] ?? 0) >= LEVEL[required]

/** Màn hình mở đầu theo vai trò */
export const homePath = (role) =>
  ({ MANAGER: '/reports', CASHIER: '/pos' })[role] ?? '/products'
