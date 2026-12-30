import { useState, type SubmitEvent } from 'react'
import { useSearchParams } from 'react-router'
import { Plus } from 'lucide-react'
import { qs } from '../api/client'
import type { Pet } from '../api/types'
import { useApi } from '../api/useApi'
import { DataTable } from '../components/DataTable'
import { useFeedback } from '../components/FeedbackContext'
import { PetDialog } from '../components/pets/PetDialog'
import { PetProfile } from '../components/pets/PetProfile'
import { Badge, LoadError, PageHeader } from '../components/ui'
import { date, number, today } from '../lib/format'
import { daysUntil, describePet } from '../lib/pets'

/** Hồ sơ thú cưng (Cashier+). `?id=` mở một hồ sơ, `?customerId=` lọc theo chủ, `?due=1` lọc bé tới lịch tiêm hoặc sắp hết thức ăn. */
export default function PetsPage() {
  const [params, setParams] = useSearchParams()
  const id = Number(params.get('id'))
  if (id) return <PetProfile key={id} id={id} onBack={() => setParams({})} />
  return <PetList params={params} setParams={setParams} />
}

function PetList({ params, setParams }: { params: URLSearchParams; setParams: (next: Record<string, string>) => void }) {
  const feedback = useFeedback()
  const customerId = params.get('customerId') ?? ''
  const due = params.get('due') === '1'
  const [keyword, setKeyword] = useState('')
  const [q, setQ] = useState('')
  const [adding, setAdding] = useState(false)
  const pets = useApi<Pet[]>('/pets' + qs({ q, customerId, due: due ? 'true' : '' }), { live: ['services'] })

  function search(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    setQ(keyword)
    pets.reload()
  }

  const foodSoon = (p: Pet) => p.food?.nextOn && daysUntil(p.food.nextOn, today()) <= 3

  return (
    <>
      <PageHeader title="Thú cưng">
        <button type="button" className="btn btn-primary" onClick={() => setAdding(true)}>
          <Plus size={16} aria-hidden="true" />
          Thêm thú cưng
        </button>
      </PageHeader>
      <form className="toolbar" onSubmit={search}>
        <input
          className="grow"
          type="search"
          aria-label="Tìm thú cưng"
          placeholder="Tên bé, tên hoặc số điện thoại chủ..."
          value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
        />
        <button type="submit" className="btn btn-primary">
          Tìm
        </button>
        <label className="check">
          <input type="checkbox" checked={due} onChange={(e) => setParams(e.target.checked ? { due: '1' } : {})} />
          Chỉ bé cần nhắc
        </label>
        {customerId && (
          <button type="button" className="btn btn-ghost" onClick={() => setParams({})}>
            Đang lọc theo một khách, xem tất cả
          </button>
        )}
      </form>
      <LoadError of={pets} />
      <DataTable
        rows={pets.data}
        loading={pets.loading}
        empty={due ? 'Không có bé nào cần nhắc' : 'Chưa có thú cưng nào'}
        onRowClick={(p) => setParams({ id: String(p.id) })}
        columns={[
          {
            header: 'Tên',
            cell: (p) => (
              <button type="button" className="link" onClick={() => setParams({ id: String(p.id) })}>
                {p.name}
              </button>
            ),
          },
          { header: 'Bé', cell: describePet },
          {
            header: 'Chủ',
            cell: (p) => (
              <>
                {p.ownerName ?? 'Khách web'}
                <div className="muted small">{p.ownerPhone}</div>
              </>
            ),
          },
          { header: 'Dị ứng', cell: (p) => p.allergies && <span className="text-danger">{p.allergies}</span> },
          {
            header: 'Cần nhắc',
            cell: (p) =>
              (p.dueCount > 0 || foodSoon(p)) && (
                <span className="tags">
                  {p.dueCount > 0 && <Badge of={{ label: `${number(p.dueCount)} mũi tiêm`, tone: 'warn' }} />}
                  {foodSoon(p) && <Badge of={{ label: `Hết thức ăn ${date(p.food?.nextOn ?? '')}`, tone: 'warn' }} />}
                </span>
              ),
          },
        ]}
      />
      {adding && (
        <PetDialog
          pet={{ customerId: customerId ? Number(customerId) : null }}
          onClose={() => setAdding(false)}
          onSaved={(saved) => {
            feedback.success(`Đã thêm ${saved.pet.name}`)
            setParams({ id: String(saved.pet.id) })
          }}
        />
      )}
    </>
  )
}
