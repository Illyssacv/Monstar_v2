import type { Role } from '../api/types'

// Thứ bậc giống com.monstaring.model.Role: MANAGER ⊇ CASHIER ⊇ ASSISTANT
const LEVEL: Record<Role, number> = { ASSISTANT: 1, CASHIER: 2, MANAGER: 3 }

export const ROLE_LABELS: Record<Role, string> = { ASSISTANT: 'Phụ việc', CASHIER: 'Thu ngân', MANAGER: 'Quản lý' }

export const hasRole = (role: Role, required: Role) => LEVEL[role] >= LEVEL[required]

/** Màn hình mở đầu theo vai trò */
export const homePath = (role: Role) =>
  ({ MANAGER: '/reports', CASHIER: '/pos', ASSISTANT: '/products' })[role]
