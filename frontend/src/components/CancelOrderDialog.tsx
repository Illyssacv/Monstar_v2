import { useState } from 'react'
import { FormDialog } from './Dialog'
import { Field } from './ui'

const REASONS = ['Không liên lạc được khách', 'Khách đổi ý', 'Hết hàng', 'Ngoài khu vực giao hàng', 'Khách không nhận hàng']
const OTHER = 'other'

interface Props {
  order: { code: string }
  onCancel: (reason: string) => Promise<void>
  onClose: () => void
}

/** Hỏi lý do trước khi hủy đơn online. `onCancel(reason)` ném lỗi thì lỗi hiện ngay trong hộp thoại. */
export function CancelOrderDialog({ order, onCancel, onClose }: Props) {
  const [choice, setChoice] = useState('')
  return (
    <FormDialog
      title={`Hủy đơn ${order.code}`}
      submitLabel="Hủy đơn"
      closeLabel="Không hủy"
      tone="danger"
      onSubmit={(values: { reason: string }) => onCancel(choice === OTHER ? values.reason.trim() : choice)}
      onClose={onClose}
    >
      <Field label="Lý do *" hint="Khách xem được lý do này. Hàng sẽ được hoàn lại kho." wide>
        <select value={choice} onChange={(e) => setChoice(e.target.value)} required>
          <option value="" disabled>
            -- Chọn lý do --
          </option>
          {REASONS.map((r) => (
            <option key={r}>{r}</option>
          ))}
          <option value={OTHER}>Lý do khác...</option>
        </select>
      </Field>
      {choice === OTHER && (
        <Field label="Lý do cụ thể *" wide>
          <input name="reason" maxLength={200} pattern=".*\S.*" title="Nhập lý do hủy" required />
        </Field>
      )}
    </FormDialog>
  )
}
