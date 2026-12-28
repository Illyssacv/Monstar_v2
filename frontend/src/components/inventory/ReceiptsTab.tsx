import { useState } from 'react'
import { Plus } from 'lucide-react'
import { api, errorMessage } from '../../api/client'
import type { Receipt } from '../../api/types'
import { useApi } from '../../api/useApi'
import { useAuth } from '../../auth/AuthContext'
import { date, dateTime, money, number } from '../../lib/format'
import { DataTable } from '../DataTable'
import { Dialog } from '../Dialog'
import { useFeedback } from '../FeedbackContext'
import { Badge, LoadError } from '../ui'
import { ReceiptForm } from './ReceiptForm'

/** Lập phiếu nhập; quản lý xem lại được các phiếu và hủy phiếu sai. */
export function ReceiptsTab() {
  const isManager = useAuth().can('MANAGER')
  const feedback = useFeedback()
  const receipts = useApi<Receipt[]>(isManager ? '/inventory/receipts' : null, { live: ['products'] })
  const [creating, setCreating] = useState(false)
  const [openId, setOpenId] = useState<number | null>(null)
  const detail = useApi<Receipt>(openId ? `/inventory/receipts/${openId}` : null)
  const open = detail.data?.id === openId ? detail.data : null

  async function cancel(r: Receipt) {
    const ok = await feedback.confirm({
      title: 'Hủy phiếu nhập',
      message: `Hủy phiếu ${r.code}? Toàn bộ hàng của phiếu sẽ bị trừ khỏi kho.`,
      action: 'Hủy phiếu',
    })
    if (!ok) return
    try {
      await api.post(`/inventory/receipts/${r.id}/cancel`)
      feedback.success(`Đã hủy phiếu ${r.code}`)
      setOpenId(null)
      receipts.reload()
    } catch (err) {
      feedback.error(errorMessage(err))
    }
  }

  return (
    <>
      <div>
        <button type="button" className="btn btn-primary" onClick={() => setCreating(true)}>
          <Plus size={16} aria-hidden="true" />
          Lập phiếu nhập
        </button>
      </div>
      {!isManager && <p className="muted">Các phiếu đã lập chỉ quản lý xem được vì có giá nhập.</p>}
      {isManager && (
        <>
          <LoadError of={receipts} />
          <DataTable
            rows={receipts.data}
            loading={receipts.loading}
            empty="Chưa có phiếu nhập"
            onRowClick={(r) => setOpenId(r.id)}
            columns={[
              {
                header: 'Mã phiếu / Thời gian',
                nowrap: true,
                cell: (r) => (
                  <>
                    <button type="button" className="link">
                      {r.code}
                    </button>
                    <div className="muted small">{dateTime(r.createdAt)}</div>
                  </>
                ),
              },
              { header: 'Nhà cung cấp', cell: (r) => r.supplierName },
              { header: 'Người nhập', cell: (r) => r.employeeName },
              { header: 'Số dòng', numeric: true, cell: (r) => number(r.itemCount) },
              { header: 'Tổng tiền', numeric: true, nowrap: true, cell: (r) => money(r.totalCost) },
              {
                header: 'Trạng thái',
                cell: (r) => (
                  <Badge of={r.cancelledAt ? { label: 'Đã hủy', tone: 'danger' } : { label: 'Đã nhập', tone: 'ok' }} />
                ),
              },
            ]}
          />
        </>
      )}

      {creating && (
        <ReceiptForm
          onClose={() => setCreating(false)}
          onSaved={(r) => {
            setCreating(false)
            feedback.success(`Đã nhập kho theo phiếu ${r.code}`)
            receipts.reload()
          }}
        />
      )}
      {openId !== null && (
        <Dialog title={open ? `Phiếu nhập ${open.code}` : 'Phiếu nhập'} size="large" onClose={() => setOpenId(null)}>
          <div className="dialog-body stack">
            <LoadError of={detail} />
            {open && (
              <>
                <p className="muted">
                  {dateTime(open.createdAt)}, {open.employeeName}
                  {open.supplierName && `, nhà cung cấp ${open.supplierName}`}
                  {open.note && `. ${open.note}`}
                </p>
                <DataTable
                  rows={open.items}
                  columns={[
                    { header: 'Sản phẩm', cell: (b) => <span className="strong">{b.productName}</span> },
                    { header: 'Số lô', cell: (b) => b.code },
                    { header: 'Hạn', nowrap: true, cell: (b) => b.expiresOn && date(b.expiresOn) },
                    { header: 'SL', numeric: true, cell: (b) => number(b.quantity) },
                    { header: 'Giá nhập', numeric: true, nowrap: true, cell: (b) => money(b.unitCost) },
                    { header: 'Thành tiền', numeric: true, nowrap: true, cell: (b) => money((b.unitCost ?? 0) * b.quantity) },
                  ]}
                />
                <dl className="totals">
                  <dt className="total-big">Tổng tiền</dt>
                  <dd className="total-big">{money(open.totalCost)}</dd>
                </dl>
                {open.cancelledAt ? (
                  <p className="text-danger">Đã hủy lúc {dateTime(open.cancelledAt)}</p>
                ) : (
                  <div>
                    <button type="button" className="btn btn-danger-ghost" onClick={() => cancel(open)}>
                      Hủy phiếu nhập
                    </button>
                  </div>
                )}
              </>
            )}
          </div>
        </Dialog>
      )}
    </>
  )
}
