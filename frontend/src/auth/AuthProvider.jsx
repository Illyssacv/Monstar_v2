import { useCallback, useEffect, useMemo, useState } from 'react'
import { api, setOnUnauthorized, setToken } from '../api/client'
import { AuthContext } from './AuthContext'
import { hasRole } from './roles'

// sessionStorage: giữ đăng nhập khi F5, tự mất khi đóng tab
const STORAGE_KEY = 'monstaring.session'

function restoreSession() {
  try {
    const session = JSON.parse(sessionStorage.getItem(STORAGE_KEY))
    if (!session?.token) return null
    setToken(session.token)
    return session
  } catch {
    return null
  }
}

export function AuthProvider({ children }) {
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
      can: (role) => Boolean(user) && hasRole(user.role, role),
      async login(username, password) {
        const session = await api.post('/auth/login', { username, password })
        setToken(session.token)
        sessionStorage.setItem(STORAGE_KEY, JSON.stringify(session))
        setExpired(false)
        setUser(session)
      },
      passwordChanged() {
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
