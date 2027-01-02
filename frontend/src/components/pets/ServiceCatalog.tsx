import { useState } from 'react'
import { Plus, X } from 'lucide-react'
import { api, errorMessage } from '../../api/client'
import type { HotelRoom, PetService } from '../../api/types'
import { useApi } from '../../api/useApi'
import { useAuth } from '../../auth/AuthContext'
import type { InputChange } from '../../lib/form'
import { money, number, parseMoney } from '../../lib/format'
import { DataTable } from '../DataTable'
import { FormDialog } from '../Dialog'
import { useFeedback } from '../FeedbackContext'
import { Badge, Card, Field, LoadError, MoneyInput, RowActions } from '../ui'

type Values = Record<'name' | 'minutes' | 'priceSmall' | 'priceMedium' | 'priceLarge' | 'online', string>

/** Bảng giá dịch vụ và phòng khách sạn. Thu ngân xem, quản lý sửa. */
export function ServiceCatalog() {
  const feedback = useFeedback()
  const isManager = useAuth().can('MANAGER')
  const services = useApi<PetService[]>('/services', { live: ['services'] })
  const rooms = useApi<HotelRoom[]>('/services/rooms', { live: ['services'] })
  const [editing, setEditing] = useState<Partial<PetService> | null>(null)
  const [addingRoom, setAddingRoom] = useState(false)

  async function save(v: Values) {
    if (!editing) return
    const body = {
      name: v.name,
      kind: editing.kind,
      minutes: editing.kind === 'GROOM' ? Number(v.minutes) : null,
      priceSmall: parseMoney(v.priceSmall),
      priceMedium: parseMoney(v.priceMedium),
      priceLarge: parseMoney(v.priceLarge),
      online: v.online === 'true',
    }
    await (editing.id ? api.put(`/services/${editing.id}`, body) : api.post('/services', body))
    setEditing(null)
    feedback.success(`Đã lưu dịch vụ ${v.name.trim()}`)
    services.reload()
  }

  async function remove(path: string, name: string, title: string) {
    if (!(await feedback.confirm({ title, message: `Xóa ${name}? Lịch và hóa đơn cũ vẫn giữ nguyên.`, action: 'Xóa' }))) return
    try {
      await api.delete(path)
      feedback.success(`Đã xóa ${name}`)
    } catch (err) {
      feedback.error(errorMessage(err))
    }
    services.reload()
    rooms.reload()
  }

  return (
    <>
      {isManager && (
        <div className="actions">
          <button type="button" className="btn btn-primary" onClick={() => setEditing({ kind: 'GROOM' })}>
            <Plus size={16} aria-hidden="true" />
            Thêm dịch vụ
          </button>
        </div>
      )}
      <LoadError of={services} />
      <DataTable
        rows={services.data}
        loading={services.loading}
        empty="Chưa có dịch vụ nào"
        columns={[
          {
            header: 'Dịch vụ',
            cell: (s) => (
              <>
                <span className="strong">{s.name}</span>
                <div className="muted small">{s.kind === 'HOTEL' ? 'Khách sạn, giá mỗi đêm' : `${number(s.minutes)} phút`}</div>
              </>
            ),
          },
          { header: 'Dưới 5 kg', cell: (s) => money(s.priceSmall), numeric: true },
          { header: '5–15 kg', cell: (s) => money(s.priceMedium), numeric: true },
          { header: 'Trên 15 kg', cell: (s) => money(s.priceLarge), numeric: true },
          {
            header: 'Web khách',
            cell: (s) => <Badge of={s.online ? { label: 'Đặt được', tone: 'ok' } : { label: 'Chỉ ở quầy', tone: 'neutral' }} />,
          },
          ...(isManager
            ? [
                {
                  header: 'Thao tác',
                  numeric: true,
                  cell: (s: PetService) => <RowActions onEdit={() => setEditing(s)} onDelete={() => remove(`/services/${s.id}`, s.name, 'Xóa dịch vụ')} />,
                },
              ]
            : []),
        ]}
      />
      <Card title="Phòng khách sạn">
        <LoadError of={rooms} />
        {rooms.data?.length === 0 && <p className="muted">Chưa có phòng nào nên chưa nhận bé ở lại được.</p>}
        <ul className="room-list">
          {rooms.data?.map((r) => (
            <li key={r.id}>
              {r.name}
              {isManager && (
                <button type="button" className="icon-btn" aria-label={`Xóa ${r.name}`} onClick={() => remove(`/services/rooms/${r.id}`, r.name, 'Xóa phòng')}>
                  <X size={16} />
                </button>
              )}
            </li>
          ))}
          {isManager && (
            <li className="room-add">
              <button type="button" className="btn btn-ghost" onClick={() => setAddingRoom(true)}>
                <Plus size={16} aria-hidden="true" />
                Thêm phòng
              </button>
            </li>
          )}
        </ul>
      </Card>

      {addingRoom && (
        <FormDialog<{ name: string }>
          title="Thêm phòng"
          size="small"
          onClose={() => setAddingRoom(false)}
          onSubmit={async (v) => {
            await api.post('/services/rooms', v)
            setAddingRoom(false)
            rooms.reload()
          }}
        >
          <Field label="Tên phòng *" wide>
            <input name="name" maxLength={50} required />
          </Field>
        </FormDialog>
      )}
      {editing && (
        <FormDialog title={editing.id ? `Sửa ${editing.name}` : 'Thêm dịch vụ'} onSubmit={save} onClose={() => setEditing(null)}>
          <Field label="Tên dịch vụ *" wide>
            <input name="name" defaultValue={editing.name} maxLength={100} required />
          </Field>
          <Field label="Loại" hint={editing.id ? 'Không đổi được sau khi tạo' : undefined}>
            <select
              value={editing.kind}
              disabled={Boolean(editing.id)}
              onChange={(e: InputChange) => setEditing({ ...editing, kind: e.target.value as PetService['kind'] })}
            >
              <option value="GROOM">Làm theo giờ</option>
              <option value="HOTEL">Khách sạn, theo đêm</option>
            </select>
          </Field>
          {editing.kind === 'GROOM' && (
            <Field label="Thời gian làm (phút) *">
              <input name="minutes" type="number" min={15} max={480} step={15} defaultValue={editing.minutes ?? 60} required />
            </Field>
          )}
          <Field label="Giá dưới 5 kg (đ) *">
            <MoneyInput name="priceSmall" defaultValue={editing.priceSmall} required />
          </Field>
          <Field label="Giá 5–15 kg (đ) *">
            <MoneyInput name="priceMedium" defaultValue={editing.priceMedium} required />
          </Field>
          <Field label="Giá trên 15 kg (đ) *">
            <MoneyInput name="priceLarge" defaultValue={editing.priceLarge} required />
          </Field>
          <Field label="Web khách">
            <select name="online" defaultValue={String(editing.online ?? true)}>
              <option value="true">Khách đặt được</option>
              <option value="false">Chỉ đặt ở quầy</option>
            </select>
          </Field>
        </FormDialog>
      )}
    </>
  )
}
