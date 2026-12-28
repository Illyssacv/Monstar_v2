import type { Batch } from '../api/types'
import { today } from './format'
import type { StatusLabel } from './labels'

/** Báo trước hạn sử dụng bao nhiêu ngày. */
export const EXPIRY_DAYS = 30

const daysLeft = (expiresOn: string) => Math.round((Date.parse(expiresOn) - Date.parse(today())) / 86_400_000)

/** Hạn hôm nay vẫn còn dùng được, từ ngày mai mới là hết hạn. */
export const isExpired = (b: Batch) => b.expiresOn !== null && b.expiresOn < today()

/** Nhãn cho lô đã hoặc sắp hết hạn, null nếu còn xa. */
export function expiryStatus(b: Batch): StatusLabel | null {
  if (!b.expiresOn) return null
  const days = daysLeft(b.expiresOn)
  if (days < 0) return { label: 'Đã hết hạn', tone: 'danger' }
  if (days > EXPIRY_DAYS) return null
  return { label: days === 0 ? 'Hết hạn hôm nay' : `Còn ${days} ngày`, tone: 'warn' }
}
