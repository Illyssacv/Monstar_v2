import type { PaymentQr } from '../api/types'
import { money } from '../lib/format'
import { Dialog, FormDialog } from './Dialog'

interface Props {
  qr: PaymentQr
  /** Có thì hiện nút "Đã nhận tiền"; ném lỗi thì lỗi hiện ngay trong hộp thoại. */
  onPaid?: () => Promise<void>
  onClose: () => void
}

/** Mã VietQR cho khách quét. Hệ thống không tự biết tiền đã về: thu ngân phải xem tài khoản rồi mới xác nhận. */
export function QrDialog({ qr, onPaid, onClose }: Props) {
  const content = (
    <div className="qr">
      <img src={`data:image/png;base64,${qr.image}`} alt={`Mã VietQR ${money(qr.amount)}, nội dung ${qr.code}`} />
      <strong className="qr-amount">{money(qr.amount)}</strong>
      <div>
        {qr.bankName} · {qr.accountNumber}
        {qr.accountName && <div>{qr.accountName}</div>}
      </div>
      <div className="muted">Nội dung: {qr.code}</div>
      {onPaid && <p className="small">Kiểm tra tiền đã vào tài khoản rồi mới bấm “Đã nhận tiền”.</p>}
    </div>
  )
  const title = 'Khách quét mã để chuyển khoản'
  if (!onPaid) {
    return (
      <Dialog title={title} size="small" onClose={onClose}>
        <div className="dialog-body">{content}</div>
      </Dialog>
    )
  }
  return (
    <FormDialog title={title} submitLabel="Đã nhận tiền" closeLabel="Quay lại" onSubmit={onPaid} onClose={onClose}>
      <div className="field-wide">{content}</div>
    </FormDialog>
  )
}
