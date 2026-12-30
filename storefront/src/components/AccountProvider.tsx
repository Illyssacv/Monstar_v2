import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { AccountContext, session, type Account, type Profile } from '../lib/account'
import { api, ApiError } from '../lib/api'
import { savedTokens } from '../lib/orders'

/** Giữ tài khoản đang đăng nhập. Đăng nhập không bắt buộc, nên lỗi ở đây không được chặn việc mua hàng. */
export function AccountProvider({ children }: { children: ReactNode }) {
  const [account, setAccount] = useState<Account | null>(null)
  const [loading, setLoading] = useState(() => session.get() !== null)
  const [available, setAvailable] = useState(false)

  const end = useCallback(() => {
    session.set(null)
    setAccount(null)
  }, [])

  useEffect(() => {
    api.get<{ available: boolean }>('/shop/account/available').then(
      (r) => setAvailable(r.available),
      () => undefined, // không hỏi được thì ẩn chỗ đăng nhập
    )
    if (!session.get()) return
    api
      .get<Account>('/shop/account')
      .then(setAccount, (err: unknown) => {
        if (err instanceof ApiError && err.status === 401) session.set(null)
      })
      .finally(() => setLoading(false))
  }, [])

  const value = useMemo(
    () => ({
      account,
      loading,
      available,
      sendCode: (email: string) => api.post<{ minutes: number }>('/shop/account/code', { email }),
      login: async (email: string, code: string) => {
        const body = { email, code, orders: savedTokens() } // đơn đã đặt trên máy này vào chung tài khoản
        const result = await api.post<{ token: string; account: Account }>('/shop/account/login', body)
        session.set(result.token)
        setAccount(result.account)
      },
      saveProfile: async (profile: Profile) => setAccount(await api.put<Account>('/shop/account', profile)),
      logout: async () => {
        await api.post('/shop/account/logout').catch(() => undefined) // mất mạng vẫn phải thoát được trên máy này
        end()
      },
      remove: async () => {
        await api.delete('/shop/account')
        end()
      },
    }),
    [account, loading, available, end],
  )

  return <AccountContext value={value}>{children}</AccountContext>
}
