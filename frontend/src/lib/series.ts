import type { SalesReport } from '../api/types'
import { date } from './format'

const DAY = 86_400_000
const MAX_DAILY_BARS = 92

/** Một cột của biểu đồ doanh thu: một ngày hoặc một tháng. */
interface Point {
  key: string
  label: string
  title: string
  revenue: number
  orderCount: number
}

export interface Series {
  unit: 'ngày' | 'tháng'
  points: Point[]
}

/**
 * API chỉ trả những ngày có hóa đơn. Bù ngày trống bằng 0 để trục thời gian liền mạch,
 * và gộp theo tháng khi khoảng quá dài.
 */
export function buildSeries({ from, to, byDay }: SalesReport): Series {
  const byDate = new Map(byDay.map((d) => [d.date, d]))
  const days: Point[] = []
  for (let t = Date.parse(from); t <= Date.parse(to); t += DAY) {
    const key = new Date(t).toISOString().slice(0, 10)
    const { revenue = 0, orderCount = 0 } = byDate.get(key) ?? {}
    days.push({ key, label: date(key).slice(0, 5), title: date(key), revenue, orderCount })
  }
  if (days.length <= MAX_DAILY_BARS) return { unit: 'ngày', points: days }

  const months = new Map<string, Point>()
  for (const d of days) {
    const key = d.key.slice(0, 7)
    const label = date(key)
    const m = months.get(key) ?? { key, label, title: `Tháng ${label}`, revenue: 0, orderCount: 0 }
    m.revenue += d.revenue
    m.orderCount += d.orderCount
    months.set(key, m)
  }
  return { unit: 'tháng', points: [...months.values()] }
}
