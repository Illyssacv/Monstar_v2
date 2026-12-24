import { useState } from 'react'
import { compact, money } from '../lib/format'
import type { Series } from '../lib/series'
import { KeyedTable } from './DataTable'

const MAX_X_LABELS = 6

/** Biểu đồ cột một chuỗi. */
export function RevenueChart({ points, unit }: Series) {
  const [active, setActive] = useState<number | null>(null)
  const max = Math.max(0, ...points.map((p) => p.revenue))
  if (max === 0) return <p className="empty">Chưa có doanh thu trong khoảng này</p>

  const step = niceStep(max / 4)
  const top = Math.ceil(max / step) * step
  const ticks = Array.from({ length: Math.round(top / step) + 1 }, (_, i) => i * step)
  const labelEvery = Math.ceil(points.length / MAX_X_LABELS)
  const hovered = active === null ? undefined : points[active]
  const center = (i: number) => ((i + 0.5) / points.length) * 100

  return (
    <>
      <div className="chart" role="img" aria-label={`Biểu đồ doanh thu theo ${unit}, cao nhất ${money(max)}. Số liệu có trong bảng bên dưới.`}>
        <div className="chart-plot" onMouseLeave={() => setActive(null)}>
          {ticks.map((t) => (
            <div key={t} className="chart-grid" style={{ bottom: `${(t / top) * 100}%` }}>
              <span>{compact(t)}</span>
            </div>
          ))}
          <div className="chart-bars">
            {points.map((p, i) => (
              <div
                key={p.key}
                className={`chart-col ${active === i ? 'is-active' : ''}`}
                onMouseEnter={() => setActive(i)}
                onClick={() => setActive(i)}
              >
                <div className="chart-bar" style={{ height: `${(p.revenue / top) * 100}%` }} />
              </div>
            ))}
          </div>
          {active !== null && hovered && (
            <div
              className="chart-tip"
              style={{ left: `clamp(80px, ${center(active)}%, calc(100% - 80px))` }}
            >
              <strong>{money(hovered.revenue)}</strong>
              <span>
                {hovered.title} · {hovered.orderCount} hóa đơn
              </span>
            </div>
          )}
        </div>
        <div className="chart-x">
          {points.map(
            (p, i) =>
              i % labelEvery === 0 && (
                <span key={p.key} style={{ left: `${center(i)}%` }}>
                  {p.label}
                </span>
              ),
          )}
        </div>
      </div>
      <details className="chart-table">
        <summary>Xem dạng bảng</summary>
        <KeyedTable
          rowKey={(p) => p.key}
          rows={points.filter((p) => p.orderCount > 0)}
          columns={[
            { header: unit === 'tháng' ? 'Tháng' : 'Ngày', cell: (p) => p.title },
            { header: 'Số hóa đơn', cell: (p) => p.orderCount, numeric: true },
            { header: 'Doanh thu', cell: (p) => money(p.revenue), numeric: true },
          ]}
        />
      </details>
    </>
  )
}

/** Làm tròn lên bước 1 / 2 / 2.5 / 5 × 10^n */
function niceStep(raw: number) {
  const pow = 10 ** Math.floor(Math.log10(raw))
  return ([1, 2, 2.5, 5].find((m) => m * pow >= raw) ?? 10) * pow
}
