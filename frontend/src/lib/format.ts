const numberFmt = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 0 })
const compactFmt = new Intl.NumberFormat('vi-VN', { notation: 'compact', maximumFractionDigits: 1 })
const pad = (n: number) => String(n).padStart(2, '0')

export const number = (n: number | null | undefined) => numberFmt.format(n ?? 0)
export const money = (n: number | null | undefined) => `${number(n)} đ`
export const compact = (n: number) => compactFmt.format(n)

/** Dạng số tiền VND nhập được, dùng cho cả thuộc tính `pattern`: 50000, 50.000, 50,000 hoặc 50 000 */
export const MONEY_PATTERN = String.raw`\s*(\d+|\d{1,3}([., ])\d{3}(\2\d{3})*)\s*`
const moneyRegex = new RegExp(`^${MONEY_PATTERN}$`)

/** "50.000" -> 50000; trả NaN nếu không đọc được. Không dùng Number() vì nó hiểu "50.000" là 50. */
export const parseMoney = (text: string) => (moneyRegex.test(text) ? Number(text.replace(/[., ]/g, '')) : NaN)

/** OffsetDateTime -> "dd/MM/yyyy HH:mm" */
export function dateTime(iso: string | null) {
  if (!iso) return ''
  const d = new Date(iso)
  return `${pad(d.getDate())}/${pad(d.getMonth() + 1)}/${d.getFullYear()} ${clock(iso)}`
}

/** OffsetDateTime -> "HH:mm" */
export function clock(iso: string | null) {
  if (!iso) return '—'
  const d = new Date(iso)
  return `${pad(d.getHours())}:${pad(d.getMinutes())}`
}

/** 270 -> "4 giờ 30" */
export const duration = (minutes: number) =>
  `${number(Math.floor(minutes / 60))} giờ${minutes % 60 > 0 ? ` ${pad(minutes % 60)}` : ''}`

/** LocalTime "07:30:00" -> "07:30" */
export const localTime = (t: string) => t.slice(0, 5)

/** LocalDate "2026-12-07" -> "07/12/2026" (không qua Date để tránh lệch múi giờ) */
export const date = (iso: string) => iso.split('-').reverse().join('/')

/** Date -> "yyyy-MM-dd" theo giờ địa phương */
export const isoDate = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`

export const today = () => isoDate(new Date())

export function firstDayOfMonth() {
  const d = new Date()
  return isoDate(new Date(d.getFullYear(), d.getMonth(), 1))
}

/** Chuỗi trống -> null, đúng quy ước "không nhập" của API */
export const trimToNull = (s: string) => s.trim() || null
