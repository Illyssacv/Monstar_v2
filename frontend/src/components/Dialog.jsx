import { useEffect, useId, useRef, useState } from 'react'
import { X } from 'lucide-react'
import { Banner } from './ui'

export function Dialog({ title, onClose, children, size }) {
  const ref = useRef(null)
  const titleId = useId()
  const [opener] = useState(() => document.activeElement)

  useEffect(() => {
    const dialog = ref.current
    if (!dialog.open) dialog.showModal()
    dialog.querySelector('[data-autofocus], .dialog-body :is(input:not([readonly]), select)')?.focus()
    return () => opener?.focus?.()
  }, [opener])

  return (
    <dialog ref={ref} className={`dialog ${size ? `dialog-${size}` : ''}`} aria-labelledby={titleId} onClose={onClose}>
      <div className="dialog-head">
        <h2 id={titleId} className="section-title">
          {title}
        </h2>
        <button type="button" className="icon-btn" aria-label="Đóng" onClick={onClose}>
          <X size={18} />
        </button>
      </div>
      {children}
    </dialog>
  )
}

/**
 * Form thêm/sửa trong hộp thoại. `onSubmit` nhận object { name: value } của các ô nhập;
 * nếu nó ném lỗi thì thông báo hiện ngay trong form và dữ liệu đang nhập được giữ nguyên.
 */
export function FormDialog({
  title,
  onSubmit,
  onClose,
  submitLabel = 'Lưu',
  closeLabel = 'Hủy',
  tone = 'primary',
  children,
}) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)

  async function submit(e) {
    e.preventDefault()
    const values = Object.fromEntries(new FormData(e.currentTarget))
    setBusy(true)
    setError(null)
    try {
      await onSubmit(values)
    } catch (err) {
      setError(err.message)
      setBusy(false)
    }
  }

  return (
    <Dialog title={title} onClose={onClose}>
      <form onSubmit={submit}>
        <div className="dialog-body">
          {error && <Banner tone="error">{error}</Banner>}
          <div className="form-grid">{children}</div>
        </div>
        <div className="dialog-foot">
          <button type="button" className="btn btn-ghost" onClick={onClose}>
            {closeLabel}
          </button>
          <button type="submit" className={`btn btn-${tone}`} disabled={busy}>
            {busy ? 'Đang gửi...' : submitLabel}
          </button>
        </div>
      </form>
    </Dialog>
  )
}
