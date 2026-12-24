import { useMemo, useState, type SubmitEvent } from 'react'
import { qs } from '../api/client'
import type { SalesReport } from '../api/types'
import { useApi } from '../api/useApi'
import { KeyedTable } from '../components/DataTable'
import { RevenueChart } from '../components/RevenueChart'
import { Card, LoadError, PageHeader } from '../components/ui'
import type { InputChange } from '../lib/form'
import { firstDayOfMonth, money, number, today } from '../lib/format'
import { buildSeries } from '../lib/series'

/** UC-01 Báo cáo doanh thu (Manager). */
export default function ReportsPage() {
  const [draft, setDraft] = useState(() => ({ from: firstDayOfMonth(), to: today() }))
  const [range, setRange] = useState(draft)
  const report = useApi<SalesReport>('/reports/sales' + qs(range))
  const { data } = report
  const series = useMemo(() => data && buildSeries(data), [data])

  const bind = (name: keyof typeof draft) => ({
    value: draft[name],
    onChange: (e: InputChange) => setDraft((d) => ({ ...d, [name]: e.target.value })),
  })

  function apply(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    setRange(draft)
    report.reload()
  }

  return (
    <>
      <PageHeader title="Báo cáo doanh thu" />
      <form className="toolbar" onSubmit={apply}>
        <label className="inline-field">
          Từ <input type="date" required {...bind('from')} />
        </label>
        <label className="inline-field">
          Đến <input type="date" required {...bind('to')} />
        </label>
        <button type="submit" className="btn btn-primary">
          Xem báo cáo
        </button>
      </form>
      <LoadError of={report} />

      {!data && report.loading && <p className="empty">Đang tải...</p>}
      {data && series && (
        <div className="report" aria-busy={report.loading || undefined}>
          <div className="stats">
            <Stat label="Doanh thu" value={money(data.summary.revenue)} />
            <Stat label="Số hóa đơn" value={number(data.summary.orderCount)} />
            <Stat label="Trung bình / HĐ" value={money(data.summary.averageOrder)} />
          </div>
          <div className="split">
            <Card title={`Doanh thu theo ${series.unit}`} className="grow">
              <RevenueChart key={`${data.from}_${data.to}`} {...series} />
            </Card>
            <Card title="Top sản phẩm bán chạy" className="side side-wide">
              <KeyedTable
                rows={data.topProducts}
                rowKey={(p) => p.productId}
                empty="Chưa có dữ liệu"
                columns={[
                  { header: 'Sản phẩm', cell: (p) => p.name },
                  { header: 'SL', cell: (p) => number(p.quantity), numeric: true },
                  { header: 'Doanh thu', cell: (p) => money(p.revenue), numeric: true },
                ]}
              />
            </Card>
          </div>
        </div>
      )}
    </>
  )
}

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <div className="card">
      <div className="muted">{label}</div>
      <div className="stat-value">{value}</div>
    </div>
  )
}
