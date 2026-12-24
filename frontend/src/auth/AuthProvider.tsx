import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { api, setOnUnauthorized, setToken } from '../api/client'
import type { Role, Session } from '../api/types'
import { AuthContext } from './AuthContext'
import { hasRole } from './roles'

// sessionStorage: giữ đăng nhập khi F5, tự mất khi đóng tab
const STORAGE_KEY = 'monstaring.session'

function restoreSession(): Session | null {
  try {
    const session = JSON.parse(sessionStorage.getItem(STORAGE_KEY) ?? 'null') as Session | null
    if (!session?.token) return null
    setToken(session.token)
    return session
  } catch {
    return null
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState(restoreSession)
  const [expired, setExpired] = useState(false)

  const clear = useCallback(() => {
    setToken(null)
    sessionStorage.removeItem(STORAGE_KEY)
    setUser(null)
  }, [])

  useEffect(() => {
    setOnUnauthorized(() => {
      clear()
      setExpired(true)
    })
  }, [clear])

  const value = useMemo(
    () => ({
      user,
      expired,
      can: (role: Role) => user !== null && hasRole(user.role, role),
      async login(username: string, password: string) {
        const session = await api.post<Session>('/auth/login', { username, password })
        setToken(session.token)
        sessionStorage.setItem(STORAGE_KEY, JSON.stringify(session))
        setExpired(false)
        setUser(session)
      },
      passwordChanged() {
        if (!user) return
        const session = { ...user, mustChangePassword: false }
        sessionStorage.setItem(STORAGE_KEY, JSON.stringify(session))
        setUser(session)
      },
      async logout() {
        try {
          await api.post('/auth/logout')
        } catch {
          // Server không phản hồi thì vẫn đăng xuất ở phía client
        }
        clear()
        setExpired(false)
      },
    }),
    [user, expired, clear],
  )

  return <AuthContext value={value}>{children}</AuthContext>
}
