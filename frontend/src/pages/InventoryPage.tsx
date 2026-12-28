import { useState } from 'react'
import { useAuth } from '../auth/AuthContext'
import { BatchesTab } from '../components/inventory/BatchesTab'
import { ReceiptsTab } from '../components/inventory/ReceiptsTab'
import { StockTab } from '../components/inventory/StockTab'
import { SuppliersTab } from '../components/inventory/SuppliersTab'
import { PageHeader } from '../components/ui'

const TABS = [
  { name: 'Tổng quan', view: StockTab, managerOnly: false },
  { name: 'Phiếu nhập', view: ReceiptsTab, managerOnly: false },
  { name: 'Lô hàng', view: BatchesTab, managerOnly: false },
  { name: 'Nhà cung cấp', view: SuppliersTab, managerOnly: true },
]

/** UC-08 Quản lý kho. */
export default function InventoryPage() {
  const isManager = useAuth().can('MANAGER')
  const [tab, setTab] = useState(0)
  const { view: View } = TABS[tab] ?? { view: StockTab }

  return (
    <>
      <PageHeader title="Quản lý kho" />
      <div className="segmented tabs" role="radiogroup" aria-label="Phần của màn hình kho">
        {TABS.map(
          (t, i) =>
            (isManager || !t.managerOnly) && (
              <label key={t.name}>
                <input type="radio" name="inventory-tab" checked={tab === i} onChange={() => setTab(i)} />
                <span>{t.name}</span>
              </label>
            ),
        )}
      </div>
      <View />
    </>
  )
}
