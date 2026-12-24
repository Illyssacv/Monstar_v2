import { createContext, useContext } from 'react'
import type { Role, Session } from '../api/types'

interface Auth {
  user: Session | null
  /** Phiên vừa hết hạn, để trang đăng nhập báo cho người dùng. */
  expired: boolean
  can: (role: Role) => boolean
  login: (username: string, password: string) => Promise<void>
  passwordChanged: () => void
  logout: () => Promise<void>
}

export const AuthContext = createContext<Auth | null>(null)

export function useAuth() {
  const auth = useContext(AuthContext)
  if (!auth) throw new Error('useAuth phải nằm trong AuthProvider')
  return auth
}
