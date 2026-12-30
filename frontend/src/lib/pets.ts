import type { Appointment, Pet, PetService, ServiceLine, Species } from '../api/types'
import { clock, date, isoDate, number } from './format'

export const SPECIES_LABELS: Record<Species, string> = { DOG: 'Chó', CAT: 'Mèo', OTHER: 'Khác' }
export const SEX_LABELS = { MALE: 'Đực', FEMALE: 'Cái' }

/** Ba mức giá theo cân nặng, khớp PetService.priceFor trong module shared. */
export const SIZES = [
  { size: 'SMALL', label: 'Dưới 5 kg', price: (s: PetService) => s.priceSmall },
  { size: 'MEDIUM', label: '5–15 kg', price: (s: PetService) => s.priceMedium },
  { size: 'LARGE', label: 'Trên 15 kg', price: (s: PetService) => s.priceLarge },
] as const
export type Size = (typeof SIZES)[number]['size']

export const sizeOf = (weightKg: number): Size => (weightKg < 5 ? 'SMALL' : weightKg > 15 ? 'LARGE' : 'MEDIUM')
export const priceOf = (s: PetService, size: Size) => SIZES.find((x) => x.size === size)?.price(s) ?? 0

const kg = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 1 })
export const weight = (value: number) => `${kg.format(value)} kg`

/** "Chó Poodle"; giống đã ghi "Mèo ta" thì không lặp lại chữ Mèo. */
function breedName({ species, breed }: Pick<Pet, 'species' | 'breed'>) {
  const label = species === 'OTHER' ? '' : SPECIES_LABELS[species]
  if (breed?.toLowerCase().startsWith(label.toLowerCase())) return breed
  return [label, breed].filter(Boolean).join(' ')
}

/** "Chó Poodle, 4,2 kg" */
export const describePet = (p: Pick<Pet, 'species' | 'breed' | 'weightKg'>) =>
  `${breedName(p) || 'Bé'}, ${weight(p.weightKg)}`

/** "3 tuổi 2 tháng" */
export function age(birthDate: string) {
  const [y = 0, m = 0, d = 0] = birthDate.split('-').map(Number)
  const now = new Date()
  const months = (now.getFullYear() - y) * 12 + now.getMonth() + 1 - m - (now.getDate() < d ? 1 : 0)
  if (months < 1) return 'Dưới 1 tháng'
  if (months < 12) return `${months} tháng`
  return `${Math.floor(months / 12)} tuổi${months % 12 > 0 ? ` ${months % 12} tháng` : ''}`
}

/** "Tắm và sấy (Mochi)" */
export const serviceName = (s: ServiceLine) => (s.petName ? `${s.name} (${s.petName})` : s.name)

export const serviceNames = (a: Appointment) => a.services.map((s) => s.name).join(', ')

/** Ngày địa phương của một mốc giờ, dạng yyyy-MM-dd. */
export const dayOf = (iso: string) => isoDate(new Date(iso))

export const nightsOf = (a: Appointment) => a.services[0]?.quantity ?? 0

/** "9:00–11:00" hoặc "02/01/2027 tới 04/01/2027, 2 đêm" */
export const timeRange = (a: Appointment) =>
  a.roomId ? `${date(dayOf(a.startsAt))} tới ${date(dayOf(a.endsAt))}, ${number(nightsOf(a))} đêm` : `${clock(a.startsAt)}–${clock(a.endsAt)}`

/** Cộng `days` ngày vào "yyyy-MM-dd". */
export function addDays(iso: string, days: number) {
  const [y = 0, m = 1, d = 1] = iso.split('-').map(Number)
  return isoDate(new Date(y, m - 1, d + days))
}

const WEEKDAYS = ['Chủ Nhật', 'Thứ Hai', 'Thứ Ba', 'Thứ Tư', 'Thứ Năm', 'Thứ Sáu', 'Thứ Bảy']
export function weekday(iso: string) {
  const [y = 0, m = 1, d = 1] = iso.split('-').map(Number)
  return WEEKDAYS[new Date(y, m - 1, d).getDay()] ?? ''
}

export const daysUntil = (iso: string, from: string) => Math.round((Date.parse(iso) - Date.parse(from)) / 86_400_000)
