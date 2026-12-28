import { useState } from 'react'
import { Plus } from 'lucide-react'
import { api, errorMessage } from '../api/client'
import type { Voucher } from '../api/types'
import { useApi } from '../api/useApi'
import { DataTable } from '../components/DataTable'
import { FormDialog } from '../components/Dialog'
import { useFeedback } from '../components/FeedbackContext'
import { Badge, Field, LoadError, MoneyInput, PageHeader, RowActions } from '../components/ui'
import { voucherLabel } from '../lib/discount'
import type { InputChange } from '../lib/form'
import { date, money, number, parseMoney, today, trimToNull } from '../lib/format'
import type { StatusLabel } from '../lib/labels'

type FormFields = Record<
  'code' | 'name' | 'kind' | 'value' | 'maxDiscount' | 'minOrder' | 'startsOn' | 'endsOn' | 'maxUses' | 'maxUsesPerCustomer' | 'active',
  string
>

const numberOrNull = (text = '') => (text.trim() ? parseMoney(text) : null)

function statusOf(v: Voucher): StatusLabel {
  if (!v.active) return { label: 'Tạm dừng', tone: 'neutral' }
  if (v.endsOn && v.endsOn < today()) return { label: 'Hết hạn', tone: 'danger' }
  if (v.maxUses !== null && v.used >= v.maxUses) return { label: 'Hết lượt', tone: 'danger' }
  if (v.startsOn && v.startsOn > today()) return { label: 'Chưa tới ngày', tone: 'warn' }
  return { label: 'Đang chạy', tone: 'ok' }
}

function period(v: Voucher) {
  if (v.startsOn && v.endsOn) return `${date(v.startsOn)} – ${date(v.endsOn)}`
  if (v.startsOn) return `Từ ${date(v.startsOn)}`
  return v.endsOn ? `Tới ${date(v.endsOn)}` : 'Không thời hạn'
}

/** Mã khuyến mãi dùng ở quầy và web khách (Manager). */
export default function VouchersPage() {
  const feedback = useFeedback()
  const vouchers = useApi<Voucher[]>('/vouchers', { live: ['orders'] })
  const [editing, setEditing] = useState<Partial<Voucher> | null>(null)
  const [kind, setKind] = useState<Voucher['kind']>('PERCENT')

  function open(v: Partial<Voucher>) {
    setKind(v.kind ?? 'PERCENT')
    setEditing(v)
  }

  async function save(values: FormFields) {
    const body = {
      code: values.code,
      name: values.name.trim(),
      kind,
      value: parseMoney(values.value),
      maxDiscount: kind === 'PERCENT' ? numberOrNull(values.maxDiscount) : null,
      minOrder: numberOrNull(values.minOrder) ?? 0,
      startsOn: trimToNull(values.startsOn),
      endsOn: trimToNull(values.endsOn),
      maxUses: numberOrNull(values.maxUses),
      maxUsesPerCustomer: numberOrNull(values.maxUsesPerCustomer),
      active: values.active === 'true',
    }
    const saved = editing?.id
      ? await api.put<Voucher>(`/vouchers/${editing.id}`, body)
      : await api.post<Voucher>('/vouchers', body)
    setEditing(null)
    feedback.success(`Đã lưu mã ${saved.code}`)
    vouchers.reload()
  }

  async function remove(v: Voucher) {
    const ok = await feedback.confirm({
      title: 'Xóa mã khuyến mãi',
      message: `Xóa mã ${v.code}? Các hóa đơn đã dùng mã vẫn giữ nguyên số tiền giảm.`,
      action: 'Xóa mã',
    })
    if (!ok) return
    try {
      await api.delete(`/vouchers/${v.id}`)
      feedback.success(`Đã xóa mã ${v.code}`)
      vouchers.reload()
    } catch (err) {
      feedback.error(errorMessage(err))
    }
  }

  return (
    <>
      <PageHeader title="Khuyến mãi">
        <button type="button" className="btn btn-primary" onClick={() => open({})}>
          <Plus size={16} aria-hidden="true" />
          Thêm mã
        </button>
      </PageHeader>

      <LoadError of={vouchers} />
      <DataTable
        rows={vouchers.data}
        loading={vouchers.loading}
        empty="Chưa có mã khuyến mãi"
        columns={[
          {
            header: 'Mã',
            cell: (v) => (
              <>
                <span className="strong">{v.code}</span>
                <div className="muted small">{v.name}</div>
              </>
            ),
          },
          {
            header: 'Ưu đãi',
            cell: (v) => (
              <>
                {voucherLabel(v)}
                {v.minOrder > 0 && <div className="muted small">Đơn từ {money(v.minOrder)}</div>}
              </>
            ),
          },
          { header: 'Thời hạn', cell: period },
          {
            header: 'Đã dùng',
            numeric: true,
            cell: (v) => (
              <>
                {number(v.used)}
                {v.maxUses !== null && ` / ${number(v.maxUses)}`}
                {v.maxUsesPerCustomer !== null && (
                  <div className="muted small">{number(v.maxUsesPerCustomer)} lượt mỗi khách</div>
                )}
              </>
            ),
          },
          { header: 'Trạng thái', cell: (v) => <Badge of={statusOf(v)} /> },
          {
            header: 'Thao tác',
            numeric: true,
            cell: (v) => <RowActions onEdit={() => open(v)} onDelete={() => remove(v)} />,
          },
        ]}
      />

      {editing && (
        <FormDialog
          title={editing.id ? `Sửa mã ${editing.code}` : 'Thêm mã khuyến mãi'}
          onSubmit={save}
          onClose={() => setEditing(null)}
        >
          <Field label="Mã *" hint="3–30 chữ không dấu, số, gạch nối">
            <input
              name="code"
              className="code-input"
              defaultValue={editing.code}
              pattern="\s*[A-Za-z0-9_\-]{3,30}\s*"
              title="3–30 chữ không dấu, số, gạch nối"
              autoComplete="off"
              required
            />
          </Field>
          <Field label="Tên *" hint="Khách thấy tên này khi nhập mã">
            <input name="name" defaultValue={editing.name} maxLength={100} required />
          </Field>
          <Field label="Kiểu giảm">
            <select name="kind" value={kind} onChange={(e: InputChange) => setKind(e.target.value as Voucher['kind'])}>
              <option value="PERCENT">Theo phần trăm</option>
              <option value="AMOUNT">Số tiền cố định</option>
            </select>
          </Field>
          {kind === 'PERCENT' ? (
            <Field label="Mức giảm (%) *">
              <input name="value" type="number" min="1" max="100" step="1" defaultValue={editing.value} required />
            </Field>
          ) : (
            <Field label="Mức giảm (đ) *">
              <MoneyInput name="value" defaultValue={editing.value} required />
            </Field>
          )}
          {kind === 'PERCENT' && (
            <Field label="Giảm tối đa (đ)" hint="Để trống là không chặn">
              <MoneyInput name="maxDiscount" defaultValue={editing.maxDiscount ?? ''} />
            </Field>
          )}
          <Field label="Đơn tối thiểu (đ)" hint="Tính trên tiền hàng, chưa gồm phí giao">
            <MoneyInput name="minOrder" defaultValue={editing.minOrder || ''} />
          </Field>
          <Field label="Từ ngày">
            <input name="startsOn" type="date" defaultValue={editing.startsOn ?? ''} />
          </Field>
          <Field label="Tới hết ngày">
            <input name="endsOn" type="date" defaultValue={editing.endsOn ?? ''} />
          </Field>
          <Field label="Tổng số lượt" hint="Để trống là không giới hạn">
            <input name="maxUses" type="number" min="1" step="1" defaultValue={editing.maxUses ?? ''} />
          </Field>
          <Field label="Số lượt mỗi khách" hint="Nhận ra khách theo số điện thoại">
            <input name="maxUsesPerCustomer" type="number" min="1" step="1" defaultValue={editing.maxUsesPerCustomer ?? ''} />
          </Field>
          <Field label="Trạng thái">
            <select name="active" defaultValue={String(editing.active ?? true)}>
              <option value="true">Cho dùng</option>
              <option value="false">Tạm dừng</option>
            </select>
          </Field>
        </FormDialog>
      )}
    </>
  )
}
