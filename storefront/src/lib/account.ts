import { createContext, useContext } from 'react'
import { load, save } from './storage'

export interface Account {
  id: number
  email: string
  /** Thông tin giao hàng để điền sẵn, null khi chưa lưu. */
  fullName: string | null
  phone: string | null
  address: string | null
}

export type Profile = Pick<Account, 'fullName' | 'phone' | 'address'>

interface AccountState {
  /** null khi chưa đăng nhập. */
  account: Account | null
  /** Đang kiểm tra phiên đã lưu lúc mở trang. */
  loading: boolean
  /** Cửa hàng có mở đăng nhập không. */
  available: boolean
  sendCode: (email: string) => Promise<{ minutes: number }>
  login: (email: string, code: string) => Promise<void>
  saveProfile: (profile: Profile) => Promise<void>
  logout: () => Promise<void>
  remove: () => Promise<void>
}

export const AccountContext = createContext<AccountState | null>(null)

export function useAccount() {
  const account = useContext(AccountContext)
  if (!account) throw new Error('useAccount phải nằm trong AccountProvider')
  return account
}

const KEY = 'monstaring.shop.session'

/** Phiên đăng nhập của khách trên trình duyệt này. */
export const session = {
  get: () => load<string | null>(KEY, null),
  set: (token: string | null) => save(KEY, token),
}

/** Khách nhập số có dấu cách, chấm hoặc gạch; API nhận số liền. */
export const cleanPhone = (phone: string) => phone.replace(/[\s.-]/g, '')

export const PHONE_PATTERN = String.raw`\s*0([\s.\-]*[0-9]){9,10}\s*`
