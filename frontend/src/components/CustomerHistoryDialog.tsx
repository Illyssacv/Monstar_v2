import type { Customer, CustomerHistory, LoyaltyPolicy } from '../api/types'
import { useApi } from '../api/useApi'
import { dateTime, money, number } from '../lib/format'
import { ORDER_STATUS } from '../lib/labels'
import { DataTable } from './DataTable'
import { Dialog } from './Dialog'
import { Badge, LoadError } from './ui'

/** Hạng, hóa đơn và lịch sử điểm của một khách. */
export function CustomerHistoryDialog({ customer: c, onClose }: { customer: Customer; onClose: () => void }) {
  const history = useApi<CustomerHistory>(`/customers/${c.id}/history`)
  const policy = useApi<LoyaltyPolicy>('/customers/loyalty').data
  const next = policy?.tiers.find((t) => t.minSpent > c.totalSpent)

  return (
    <Dialog title={c.fullName} size="large" onClose={onClose}>
      <div className="dialog-body stack">
        <p>
          Hạng <b>{c.tier}</b>, đã mua {money(c.totalSpent)}, còn <b>{number(c.loyaltyPoints)} điểm</b>.
          {next && ` Mua thêm ${money(next.minSpent - c.totalSpent)} để lên hạng ${next.name}.`}
        </p>
        <LoadError of={history} />
        <h3 className="section-title">Hóa đơn</h3>
        <DataTable
          rows={history.data?.orders ?? null}
          loading={history.loading}
          empty="Chưa mua lần nào"
          columns={[
            {
              header: 'Mã HĐ / Thời gian',
              nowrap: true,
              cell: (o) => (
                <>
                  <span className="strong">{o.code}</span>
                  <div className="muted small">{dateTime(o.createdAt)}</div>
                </>
              ),
            },
            { header: 'Thành tiền', numeric: true, cell: (o) => money(o.finalAmount - o.refundedAmount) },
            { header: 'Trạng thái', cell: (o) => <Badge of={ORDER_STATUS[o.status]} /> },
          ]}
        />
        <h3 className="section-title">Điểm</h3>
        <DataTable
          rows={history.data?.points ?? null}
          loading={history.loading}
          empty="Điểm chưa thay đổi lần nào"
          columns={[
            { header: 'Thời gian', nowrap: true, cell: (p) => dateTime(p.at) },
            {
              header: 'Lý do',
              cell: (p) => (
                <>
                  {p.reason}
                  {p.orderCode && <div className="muted small">{p.orderCode}</div>}
                </>
              ),
            },
            { header: 'Thay đổi', numeric: true, cell: (p) => (p.change > 0 ? `+${number(p.change)}` : number(p.change)) },
            { header: 'Còn', numeric: true, cell: (p) => number(p.balance) },
          ]}
        />
      </div>
    </Dialog>
  )
}
