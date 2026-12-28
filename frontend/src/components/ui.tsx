import type { ComponentProps, ReactNode } from 'react'
import type { Product } from '../api/types'
import { money, MONEY_PATTERN } from '../lib/format'
import type { StatusLabel } from '../lib/labels'

export function PageHeader({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="page-header">
      <title>{`${title} – Mon Staring`}</title>
      <h1 className="page-title">{title}</h1>
      {children}
    </div>
  )
}

export function Card({ title, className = '', children }: { title?: string; className?: string; children: ReactNode }) {
  return (
    <section className={`card ${className}`}>
      {title && <h2 className="section-title">{title}</h2>}
      {children}
    </section>
  )
}

interface FieldProps {
  label: string
  hint?: string
  wide?: boolean
  children: ReactNode
}

export function Field({ label, hint, wide, children }: FieldProps) {
  return (
    <label className={`field ${wide ? 'field-wide' : ''}`}>
      <span className="field-label">{label}</span>
      {children}
      {hint && <span className="field-hint">{hint}</span>}
    </label>
  )
}

/** Ô nhập số tiền; đọc giá trị bằng parseMoney(). Là ô chữ vì type="number" hiểu "50.000" thành 50. */
export function MoneyInput(props: ComponentProps<'input'>) {
  return (
    <input
      inputMode="numeric"
      autoComplete="off"
      pattern={MONEY_PATTERN}
      title="Nhập số tiền, ví dụ 50.000"
      {...props}
    />
  )
}

export type Tone = 'info' | 'success' | 'error'

export function Banner({ tone = 'info', children }: { tone?: Tone; children: ReactNode }) {
  return (
    <div className={`banner banner-${tone}`} role={tone === 'error' ? 'alert' : undefined}>
      {children}
    </div>
  )
}

/** Lỗi tải dữ liệu của useApi, kèm nút thử lại */
export function LoadError({ of }: { of: { error: string | null; reload: () => void } }) {
  if (!of.error) return null
  return (
    <Banner tone="error">
      <span>{of.error}</span>
      <button type="button" className="btn btn-ghost btn-small" onClick={of.reload}>
        Thử lại
      </button>
    </Banner>
  )
}

/** Giá bán lúc này, kèm giá gốc gạch ngang nếu đang giảm. */
export function Price({ of: p }: { of: Product }) {
  return (
    <>
      {p.sellingPrice < p.price && <s className="muted small">{money(p.price)}</s>} {money(p.sellingPrice)}
    </>
  )
}

/** `of` là một mục trong bảng nhãn trạng thái. */
export function Badge({ of }: { of: StatusLabel }) {
  return <span className={`badge badge-${of.tone}`}>{of.label}</span>
}

interface RowActionsProps {
  onEdit?: () => void
  onDelete?: () => void
  deleteLabel?: string
  /** Các nút riêng của bảng, đứng trước Sửa và Xóa. */
  children?: ReactNode
}

export function RowActions({ onEdit, onDelete, deleteLabel = 'Xóa', children }: RowActionsProps) {
  return (
    <div className="row-actions">
      {children}
      {onEdit && (
        <button type="button" className="btn btn-ghost btn-small" onClick={onEdit}>
          Sửa
        </button>
      )}
      {onDelete && (
        <button type="button" className="btn btn-danger-ghost btn-small" onClick={onDelete}>
          {deleteLabel}
        </button>
      )}
    </div>
  )
}
