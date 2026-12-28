import { useEffect, useId, useRef, useState, type ReactNode, type SubmitEvent } from 'react'
import { X } from 'lucide-react'
import { errorMessage } from '../api/client'
import { formValues } from '../lib/form'
import { Banner } from './ui'

interface DialogProps {
  title: string
  onClose: () => void
  children: ReactNode
  size?: 'small' | 'large' | 'wide'
}

export function Dialog({ title, onClose, children, size }: DialogProps) {
  const ref = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  const [opener] = useState(() => document.activeElement)

  useEffect(() => {
    const dialog = ref.current
    if (!dialog) return
    if (!dialog.open) dialog.showModal()
    dialog
      .querySelector<HTMLElement>('[data-autofocus], .dialog-body :is(input:not([readonly]), select)')
      ?.focus()
    return () => {
      if (opener instanceof HTMLElement) opener.focus()
    }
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

interface FormDialogProps<V extends object> {
  title: string
  size?: DialogProps['size']
  onSubmit: (values: V) => Promise<void>
  onClose: () => void
  submitLabel?: string
  closeLabel?: string
  tone?: 'primary' | 'danger'
  children: ReactNode
}

/**
 * Form thêm/sửa trong hộp thoại. `onSubmit` nhận object { name: value } của các ô nhập;
 * nếu nó ném lỗi thì thông báo hiện ngay trong form và dữ liệu đang nhập được giữ nguyên.
 */
export function FormDialog<V extends object>({
  title,
  size,
  onSubmit,
  onClose,
  submitLabel = 'Lưu',
  closeLabel = 'Hủy',
  tone = 'primary',
  children,
}: FormDialogProps<V>) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function submit(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    const values = formValues<V>(e.currentTarget)
    setBusy(true)
    setError(null)
    try {
      await onSubmit(values)
    } catch (err) {
      setError(errorMessage(err))
      setBusy(false)
    }
  }

  return (
    <Dialog title={title} size={size} onClose={onClose}>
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
