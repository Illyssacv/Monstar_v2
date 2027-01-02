import { useMemo, useState, type SubmitEvent } from 'react'
import { FileSpreadsheet } from 'lucide-react'
import { download, errorMessage, qs } from '../api/client'
import type { ProfitReport, ProfitTotals, SalesReport } from '../api/types'
import { useApi } from '../api/useApi'
import { KeyedTable, type Column } from '../components/DataTable'
import { useFeedback } from '../components/FeedbackContext'
import { RevenueChart } from '../components/RevenueChart'
import { Card, LoadError, PageHeader } from '../components/ui'
import type { InputChange } from '../lib/form'
import { date, firstDayOfMonth, money, number, today } from '../lib/format'
import { buildSeries } from '../lib/series'

/** UC-01 Báo cáo doanh thu (Manager). */
export default function ReportsPage() {
  const [draft, setDraft] = useState(() => ({ from: firstDayOfMonth(), to: today() }))
  const [range, setRange] = useState(draft)
  const report = useApi<SalesReport>('/reports/sales' + qs(range))
  const profit = useApi<ProfitReport>('/reports/profit' + qs(range))
  const feedback = useFeedback()
  const [exporting, setExporting] = useState(false)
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
    profit.reload()
  }

  async function exportExcel() {
    setExporting(true)
    try {
      await download('/reports/sales.xlsx' + qs(range), `bao-cao_${range.from}_${range.to}.xlsx`)
    } catch (err) {
      feedback.error(errorMessage(err))
    }
    setExporting(false)
  }

  return (
    <>
      <PageHeader title="Báo cáo doanh thu">
        <button type="button" className="btn btn-ghost" disabled={exporting} onClick={exportExcel}>
          <FileSpreadsheet size={16} aria-hidden="true" />
          {exporting ? 'Đang xuất...' : 'Xuất Excel'}
        </button>
      </PageHeader>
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
            <Stat label="Lãi gộp" value={profit.data ? money(profit.data.summary.profit) : '—'} />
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
          {data.services.length > 0 && (
            <Card title="Dịch vụ thú cưng">
              <p className="muted small">Đã trừ giảm giá. Tiền dịch vụ có trong doanh thu nhưng không tính vào lãi gộp, vì hệ thống không biết chi phí làm dịch vụ.</p>
              <KeyedTable
                rows={data.services}
                rowKey={(s) => s.serviceId}
                columns={[
                  { header: 'Dịch vụ', cell: (s) => <span className="strong">{s.name}</span> },
                  { header: 'Số lần', cell: (s) => number(s.quantity), numeric: true },
                  { header: 'Doanh thu', cell: (s) => money(s.revenue), numeric: true },
                ]}
              />
            </Card>
          )}
          <LoadError of={profit} />
          {profit.data && <Profit report={profit.data} />}
        </div>
      )}
    </>
  )
}

function Profit({ report }: { report: ProfitReport }) {
  const { unknownQuantity } = report.summary
  return (
    <>
      <Card title="Lãi gộp theo sản phẩm">
        <p className="muted small">
          Tiền hàng đã trừ giảm giá và hàng trả, không gồm phí giao. Giá vốn là giá nhập của đúng lô hàng lúc bán.
          {unknownQuantity > 0 &&
            ` Có ${number(unknownQuantity)} món không rõ giá nhập nên chưa tính vào lãi, bạn bổ sung giá ở Kho hàng > Lô hàng cho các lần bán sau.`}
        </p>
        <KeyedTable
          rows={report.byProduct}
          rowKey={(p) => p.productId}
          empty="Chưa bán món nào"
          columns={[{ header: 'Sản phẩm', cell: (p) => <span className="strong">{p.name}</span> }, ...profitColumns<{ totals: ProfitTotals }>()]}
        />
      </Card>
      <Card title="Lãi gộp theo ngày">
        <KeyedTable
          rows={report.byDay}
          rowKey={(d) => d.date}
          empty="Chưa bán món nào"
          columns={[{ header: 'Ngày', cell: (d) => date(d.date) }, ...profitColumns<{ totals: ProfitTotals }>()]}
        />
      </Card>
    </>
  )
}

const profitColumns = <T extends { totals: ProfitTotals }>(): Column<T>[] => [
  { header: 'SL', cell: ({ totals: t }) => number(t.quantity), numeric: true },
  { header: 'Tiền hàng', cell: ({ totals: t }) => money(t.revenue), numeric: true, nowrap: true },
  { header: 'Giá vốn', cell: ({ totals: t }) => money(t.cost), numeric: true, nowrap: true },
  {
    header: 'Lãi gộp',
    numeric: true,
    nowrap: true,
    cell: ({ totals: t }) => (
      <>
        <b className={t.profit < 0 ? 'text-danger' : undefined}>{money(t.profit)}</b>
        {t.unknownQuantity > 0 && <div className="muted small">{number(t.unknownQuantity)} món không rõ giá</div>}
      </>
    ),
  },
]

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <div className="card">
      <div className="muted">{label}</div>
      <div className="stat-value">{value}</div>
    </div>
  )
}
