import type { Appointment, Pet, PetService, Species } from './types'

export const SPECIES_LABELS: Record<Species, string> = { DOG: 'Chó', CAT: 'Mèo', OTHER: 'Khác' }

export const APPOINTMENT_LABELS: Record<Appointment['status'], string> = {
  PENDING: 'Chờ xác nhận',
  CONFIRMED: 'Đã xác nhận',
  DOING: 'Đang làm',
  DONE: 'Xong',
  CANCELLED: 'Đã hủy',
}

const kg = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 1 })

/** "Chó Poodle"; giống đã ghi "Mèo ta" thì không lặp lại chữ Mèo. */
function breedName({ species, breed }: Pick<Pet, 'species' | 'breed'>) {
  const label = species === 'OTHER' ? '' : SPECIES_LABELS[species]
  if (breed?.toLowerCase().startsWith(label.toLowerCase())) return breed
  return [label, breed].filter(Boolean).join(' ')
}

/** "Chó Poodle, 4,2 kg" */
export const describePet = (p: Pick<Pet, 'species' | 'breed' | 'weightKg'>) =>
  `${breedName(p) || 'Bé'}, ${kg.format(p.weightKg)} kg`

/** Giá theo cân nặng, cùng mức với PetService.priceFor trong module shared. Backend luôn tính lại. */
export const priceFor = (s: PetService, weightKg: number) => (weightKg < 5 ? s.priceSmall : weightKg > 15 ? s.priceLarge : s.priceMedium)

export const lowestPrice = (s: PetService) => Math.min(s.priceSmall, s.priceMedium, s.priceLarge)
export const fromPrice = (list: PetService[]) => Math.min(...list.map(lowestPrice))

/** 90 -> "1 tiếng 30 phút" */
export function duration(minutes: number) {
  const parts = [Math.floor(minutes / 60) && `${Math.floor(minutes / 60)} tiếng`, minutes % 60 && `${minutes % 60} phút`]
  return parts.filter(Boolean).join(' ')
}

const pad = (n: number) => String(n).padStart(2, '0')
export const isoDate = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
export const showDate = (iso: string) => iso.split('-').reverse().join('/')

export function addDays(iso: string, days: number) {
  const [y = 0, m = 1, d = 1] = iso.split('-').map(Number)
  return isoDate(new Date(y, m - 1, d + days))
}

export const nights = (from: string, to: string) => Math.max(0, Math.round((Date.parse(to) - Date.parse(from)) / 86_400_000))

/** "CN", "Thứ 2"... */
export function weekday(iso: string) {
  const [y = 0, m = 1, d = 1] = iso.split('-').map(Number)
  const day = new Date(y, m - 1, d).getDay()
  return day === 0 ? 'CN' : `Thứ ${day + 1}`
}

/** "9:00, Thứ 7 02/01/2027" hoặc "02/01/2027 tới 04/01/2027" */
export function when(a: Appointment) {
  const start = new Date(a.startsAt)
  const day = isoDate(start)
  if (a.roomId) return `${showDate(day)} tới ${showDate(isoDate(new Date(a.endsAt)))}`
  return `${start.getHours()}:${pad(start.getMinutes())}, ${weekday(day)} ${showDate(day)}`
}

export const canCancel = (a: Appointment) => (a.status === 'PENDING' || a.status === 'CONFIRMED') && Date.parse(a.startsAt) > Date.now()
