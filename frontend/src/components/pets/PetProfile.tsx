import { useState } from 'react'
import { ArrowLeft, Plus, TriangleAlert } from 'lucide-react'
import { api, errorMessage } from '../../api/client'
import type { PetDetail, Product, Vaccination } from '../../api/types'
import { useApi } from '../../api/useApi'
import { date, money, number, today } from '../../lib/format'
import { APPOINTMENT_STATUS, type StatusLabel } from '../../lib/labels'
import { addDays, age, dayOf, daysUntil, describePet, serviceNames, SEX_LABELS, weight } from '../../lib/pets'
import { FormDialog } from '../Dialog'
import { useFeedback } from '../FeedbackContext'
import { Badge, Banner, Card, Field, LoadError, PageHeader } from '../ui'
import { AppointmentDialog } from './AppointmentDialog'
import { PetDialog } from './PetDialog'
import { PetFace } from './PetFace'

const VACCINES = ['Dại', '5 bệnh (chó)', '7 bệnh (chó)', '4 bệnh (mèo)', 'Tẩy giun', 'Nhỏ ve rận']

function dueLabel(v: Vaccination): StatusLabel | null {
  if (!v.nextOn || !v.latest) return null
  const days = daysUntil(v.nextOn, today())
  if (days < 0) return { label: `Quá ${number(-days)} ngày`, tone: 'danger' }
  if (days === 0) return { label: 'Hôm nay', tone: 'warn' }
  return days <= 14 ? { label: `Còn ${number(days)} ngày`, tone: 'warn' } : { label: 'Còn hạn', tone: 'ok' }
}

export function PetProfile({ id, onBack }: { id: number; onBack: () => void }) {
  const feedback = useFeedback()
  const detail = useApi<PetDetail>(`/pets/${id}`, { live: ['services', 'orders'] })
  const [open, setOpen] = useState<'edit' | 'vaccine' | 'food' | 'book' | null>(null)
  const { pet: p, vaccinations = [], history = [], hasEmail, suggestedDays } = detail.data ?? {}
  const done = (message: string) => {
    setOpen(null)
    feedback.success(message)
    detail.reload()
  }

  async function remove(title: string, message: string, path: string, after: () => void) {
    if (!(await feedback.confirm({ title, message, action: 'Xóa' }))) return
    try {
      await api.delete(path)
      after()
    } catch (err) {
      feedback.error(errorMessage(err))
    }
  }

  const back = (
    <button type="button" className="btn btn-ghost" onClick={onBack}>
      <ArrowLeft size={16} aria-hidden="true" />
      Tất cả thú cưng
    </button>
  )
  if (!p) {
    return (
      <>
        <PageHeader title="Thú cưng">{back}</PageHeader>
        <LoadError of={detail} />
        {detail.loading && <p className="empty">Đang tải...</p>}
      </>
    )
  }

  return (
    <>
      <PageHeader title={p.name}>
        <div className="actions">
          {back}
          <button type="button" className="btn btn-ghost" onClick={() => setOpen('edit')}>
            Sửa hồ sơ
          </button>
          <button type="button" className="btn btn-primary" onClick={() => setOpen('book')}>
            <Plus size={16} aria-hidden="true" />
            Đặt lịch
          </button>
        </div>
      </PageHeader>
      <LoadError of={detail} />
      <div className="pet-head">
        <PetFace species={p.species} size={64} />
        <div>
          <div>{describePet(p)}</div>
          <div className="muted">
            Chủ: {p.ownerName ?? 'Khách web'}
            {p.ownerPhone && `, ${p.ownerPhone}`}
          </div>
        </div>
      </div>
      {p.allergies && (
        <Banner tone="error">
          <span className="with-icon">
            <TriangleAlert size={18} aria-hidden="true" />
            Dị ứng: {p.allergies}
          </span>
        </Banner>
      )}
      <div className="split">
        <div className="grow stack">
          <Card>
            <div className="page-header">
              <h2 className="section-title">Sổ tiêm phòng</h2>
              <button type="button" className="btn btn-ghost" onClick={() => setOpen('vaccine')}>
                Ghi mũi tiêm
              </button>
            </div>
            {vaccinations.length === 0 && <p className="muted">Chưa ghi mũi nào.</p>}
            <ul className="record-list">
              {vaccinations.map((v) => {
                const label = dueLabel(v)
                return (
                  <li key={v.id}>
                    <div className="grow">
                      <strong>{v.name}</strong>
                      <div className="muted small">
                        Tiêm {date(v.givenOn)}
                        {v.nextOn && v.latest && `, mũi tới ${date(v.nextOn)}`}
                      </div>
                    </div>
                    {label && <Badge of={label} />}
                    <button
                      type="button"
                      className="btn btn-danger-ghost btn-small"
                      aria-label={`Xóa mũi ${v.name} ngày ${date(v.givenOn)}`}
                      onClick={() => remove('Xóa mũi tiêm', `Xóa mũi ${v.name} ngày ${date(v.givenOn)}?`, `/pets/${id}/vaccinations/${v.id}`, detail.reload)}
                    >
                      Xóa
                    </button>
                  </li>
                )
              })}
            </ul>
          </Card>
          <Card title="Lịch sử dịch vụ">
            {history.length === 0 && <p className="muted">Chưa làm dịch vụ nào.</p>}
            <ul className="record-list">
              {history.map((a) => (
                <li key={a.id}>
                  <div className="grow">
                    <strong>{serviceNames(a)}</strong>
                    <div className="muted small">
                      {date(dayOf(a.startsAt))}
                      {a.employeeName && `, ${a.employeeName} làm`}
                      {a.roomName && `, ${a.roomName}`}
                      {a.resultNote && `. ${a.resultNote}`}
                    </div>
                  </div>
                  <Badge of={APPOINTMENT_STATUS[a.status]} />
                  <span className="nowrap">{money(a.total)}</span>
                </li>
              ))}
            </ul>
          </Card>
        </div>
        <div className="side side-stack">
          <Card title="Thông tin">
            <dl className="facts">
              <dt>Cân nặng</dt>
              <dd>{weight(p.weightKg)}</dd>
              <dt>Tuổi</dt>
              <dd>{p.birthDate ? `${age(p.birthDate)} (${date(p.birthDate)})` : 'Chưa rõ'}</dd>
              <dt>Giới tính</dt>
              <dd>{p.sex ? SEX_LABELS[p.sex] : 'Chưa rõ'}</dd>
              <dt>Triệt sản</dt>
              <dd>{p.neutered === null ? 'Chưa rõ' : p.neutered ? 'Rồi' : 'Chưa'}</dd>
              {p.staffNote && (
                <>
                  <dt>Lưu ý</dt>
                  <dd>{p.staffNote}</dd>
                </>
              )}
              <dt>Nhắc tiêm</dt>
              <dd>{!p.remindVaccine ? 'Đang tắt' : hasEmail ? 'Email trước 7 ngày' : 'Chủ chưa có email, quầy tự gọi'}</dd>
            </dl>
          </Card>
          <Card title="Thức ăn quen dùng">
            {p.food ? (
              <>
                <p>
                  <strong>{p.food.productName}</strong>
                  <br />
                  <span className="muted">
                    Mua lại sau khoảng {number(p.food.days)} ngày.{' '}
                    {p.food.nextOn ? `Lần tới khoảng ${date(p.food.nextOn)}.` : 'Chưa thấy khách mua món này.'}
                  </span>
                </p>
                <p className="muted">{!p.food.remind ? 'Không nhắc khách.' : hasEmail ? 'Email nhắc trước 3 ngày.' : 'Chủ chưa có email, quầy tự gọi.'}</p>
              </>
            ) : (
              <p className="muted">Chọn món bé hay ăn để biết khi nào khách cần mua lại.</p>
            )}
            <button type="button" className="btn btn-ghost" onClick={() => setOpen('food')}>
              {p.food ? 'Sửa' : 'Chọn thức ăn'}
            </button>
          </Card>
          <button
            type="button"
            className="btn btn-danger-ghost"
            onClick={() => remove('Xóa hồ sơ', `Xóa hồ sơ của ${p.name}? Hóa đơn cũ vẫn giữ nguyên.`, `/pets/${id}`, onBack)}
          >
            Xóa hồ sơ
          </button>
        </div>
      </div>

      {open === 'edit' && <PetDialog pet={p} onClose={() => setOpen(null)} onSaved={(saved) => done(`Đã lưu hồ sơ ${saved.pet.name}`)} />}
      {open === 'book' && (
        <AppointmentDialog
          draft={{ kind: 'GROOM', date: today(), pet: p }}
          onClose={() => setOpen(null)}
          onSaved={(a) => done(`Đã đặt lịch cho ${a.petName}, ${a.employeeName} làm`)}
        />
      )}
      {open === 'vaccine' && (
        <FormDialog<Record<'name' | 'givenOn' | 'nextOn', string>>
          title={`Ghi mũi tiêm cho ${p.name}`}
          onClose={() => setOpen(null)}
          onSubmit={async (v) => {
            await api.post(`/pets/${id}/vaccinations`, { name: v.name, givenOn: v.givenOn, nextOn: v.nextOn || null })
            done(`Đã ghi mũi ${v.name.trim()}`)
          }}
        >
          <Field label="Loại *" hint="Ghi đúng tên như lần trước để hệ thống nối các mũi với nhau" wide>
            <input name="name" list="vaccines" maxLength={100} autoComplete="off" required />
          </Field>
          <datalist id="vaccines">
            {[...new Set([...vaccinations.map((v) => v.name), ...VACCINES])].map((name) => (
              <option key={name} value={name} />
            ))}
          </datalist>
          <Field label="Ngày tiêm *">
            <input name="givenOn" type="date" max={today()} defaultValue={today()} required />
          </Field>
          <Field label="Mũi tới" hint="Để trống nếu không cần nhắc">
            <input name="nextOn" type="date" defaultValue={addDays(today(), 365)} />
          </Field>
        </FormDialog>
      )}
      {open === 'food' && <FoodDialog detail={detail.data} suggestedDays={suggestedDays ?? null} onClose={() => setOpen(null)} onSaved={() => done('Đã lưu thức ăn quen dùng')} />}
    </>
  )
}

function FoodDialog({ detail, suggestedDays, onClose, onSaved }: { detail: PetDetail | null; suggestedDays: number | null; onClose: () => void; onSaved: () => void }) {
  const products = useApi<Product[]>('/products')
  const food = detail?.pet.food
  const [productId, setProductId] = useState(String(food?.productId ?? ''))
  return (
    <FormDialog<Record<'days' | 'remind', string>>
      title="Thức ăn quen dùng"
      onClose={onClose}
      onSubmit={async (v) => {
        await api.put(`/pets/${detail?.pet.id}/food`, productId ? { productId: Number(productId), days: Number(v.days), remind: v.remind === 'true' } : {})
        onSaved()
      }}
    >
      <Field label="Sản phẩm" wide>
        <select value={productId} onChange={(e) => setProductId(e.target.value)}>
          <option value="">Không theo dõi</option>
          {products.data?.map((x) => (
            <option key={x.id} value={x.id}>
              {x.name}
            </option>
          ))}
        </select>
      </Field>
      {productId && (
        <>
          <Field label="Mua lại sau (ngày) *" hint={suggestedDays ? `Các lần trước cách nhau khoảng ${number(suggestedDays)} ngày` : undefined}>
            <input name="days" type="number" min={5} max={365} defaultValue={food?.days ?? 30} required />
          </Field>
          <Field label="Nhắc khách" hint="Hỏi khách trước khi bật">
            <select name="remind" defaultValue={String(food?.remind ?? false)}>
              <option value="false">Không nhắc</option>
              <option value="true">Email trước 3 ngày</option>
            </select>
          </Field>
        </>
      )}
    </FormDialog>
  )
}
