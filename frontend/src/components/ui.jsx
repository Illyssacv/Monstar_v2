import { MONEY_PATTERN } from '../lib/format'

export function PageHeader({ title, children }) {
  return (
    <div className="page-header">
      <title>{`${title} – Mon Staring`}</title>
      <h1 className="page-title">{title}</h1>
      {children}
    </div>
  )
}

export function Card({ title, className = '', children }) {
  return (
    <section className={`card ${className}`}>
      {title && <h2 className="section-title">{title}</h2>}
      {children}
    </section>
  )
}

export function Field({ label, hint, wide, children }) {
  return (
    <label className={`field ${wide ? 'field-wide' : ''}`}>
      <span className="field-label">{label}</span>
      {children}
      {hint && <span className="field-hint">{hint}</span>}
    </label>
  )
}

/** Ô nhập số tiền; đọc giá trị bằng parseMoney(). Là ô chữ vì type="number" hiểu "50.000" thành 50. */
export function MoneyInput(props) {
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

export function Banner({ tone = 'info', children }) {
  return (
    <div className={`banner banner-${tone}`} role={tone === 'error' ? 'alert' : undefined}>
      {children}
    </div>
  )
}

/** Lỗi tải dữ liệu của useApi, kèm nút thử lại */
export function LoadError({ of }) {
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

/** `of` là một mục trong bảng nhãn trạng thái: { label, tone } */
export function Badge({ of }) {
  return <span className={`badge badge-${of?.tone ?? 'neutral'}`}>{of?.label ?? '—'}</span>
}

export function RowActions({ onEdit, onDelete, deleteLabel = 'Xóa' }) {
  return (
    <div className="row-actions">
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
