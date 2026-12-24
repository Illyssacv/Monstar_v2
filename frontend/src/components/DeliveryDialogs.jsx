import { useRef, useState } from 'react'
import { Dialog, FormDialog } from './Dialog'
import { useFeedback } from './FeedbackContext'
import { Field } from './ui'
import { useApi } from '../api/useApi'
import { money, trimToNull } from '../lib/format'

const CARRIERS = ['Cửa hàng tự giao', 'GHTK', 'Shopee Express', 'GHN', 'Viettel Post', 'J&T Express', 'VNPost', 'Ahamove', 'Grab']

/** Ai giao đơn. `starting`: mở lúc bấm "Bắt đầu giao", lưu xong thì đơn chuyển sang Đang giao. */
export function ShipmentDialog({ order, starting, onSave, onClose }) {
  const s = order.shipment
  const [carrier, setCarrier] = useState(s?.carrier ?? CARRIERS[0])
  const known = useApi('/carriers').data?.find((c) => c.name.toLowerCase() === carrier.trim().toLowerCase())
  const codeHint = known?.autoSync
    ? `Nhập mã để trạng thái tự cập nhật từ ${known.name}`
    : known && `${known.name} tự cập nhật được, nhưng cửa hàng chưa nhập khóa API`
  return (
    <FormDialog
      title={starting ? `Giao đơn ${order.code}` : 'Sửa thông tin giao hàng'}
      submitLabel={starting ? 'Bắt đầu giao' : 'Lưu'}
      onSubmit={(v) =>
        onSave({
          carrier: v.carrier.trim(),
          phone: trimToNull(v.phone),
          trackingCode: trimToNull(v.trackingCode),
          trackingUrl: trimToNull(v.trackingUrl),
        })
      }
      onClose={onClose}
    >
      <Field label="Người giao / hãng vận chuyển *" hint="Khách xem được các thông tin này">
        <input name="carrier" list="carriers" maxLength={100} value={carrier} onChange={(e) => setCarrier(e.target.value)} required />
        <datalist id="carriers">
          {CARRIERS.map((c) => (
            <option key={c} value={c} />
          ))}
        </datalist>
      </Field>
      <Field label="Số điện thoại người giao">
        <input name="phone" type="tel" maxLength={15} defaultValue={s?.phone ?? ''} />
      </Field>
      <Field label="Mã vận đơn" hint={codeHint}>
        <input name="trackingCode" maxLength={50} defaultValue={s?.trackingCode ?? ''} />
      </Field>
      <Field label="Link theo dõi" hint="Dán link tra cứu của hãng, nếu có">
        <input name="trackingUrl" type="url" pattern="https?://.+" maxLength={500} placeholder="https://..." defaultValue={s?.trackingUrl ?? ''} />
      </Field>
    </FormDialog>
  )
}

const STATUS_TEXT = {
  PENDING: 'đã được tiếp nhận, cửa hàng muốn xác nhận lại với bạn trước khi giao',
  CONFIRMED: 'đã được xác nhận và đang chuẩn bị hàng',
  SHIPPING: 'đang được giao tới bạn',
  PAID: 'đã giao xong. Cảm ơn bạn đã mua hàng',
  CANCELLED: 'đã được hủy',
}

function messageFor(order) {
  const { shipment: s, updates } = order
  const lines = [`Mon Staring xin chào ${order.recipientName}! Đơn ${order.code} ${STATUS_TEXT[order.status]}.`]
  if (order.status === 'CANCELLED' && order.cancelReason) lines.push(`Lý do: ${order.cancelReason}.`)
  if (order.status === 'SHIPPING') {
    if (updates[0]) lines.push(`Tiến độ: ${updates[0].message}.`)
    if (s) lines.push([`Người giao: ${s.carrier}`, s.phone, s.trackingCode && `mã vận đơn ${s.trackingCode}`].filter(Boolean).join(', ') + '.')
    if (s?.trackingUrl) lines.push(`Theo dõi: ${s.trackingUrl}`)
    lines.push(`Bạn chuẩn bị ${money(order.finalAmount)} khi nhận hàng nhé.`)
  }
  return lines.join('\n')
}

/** Zalo không cho điền sẵn nội dung qua link, nên sao chép tin nhắn rồi mở khung chat để dán. */
export function ZaloDialog({ order, onClose }) {
  const feedback = useFeedback()
  const text = useRef(null)

  async function send() {
    window.open(`https://zalo.me/${order.phone}`, '_blank', 'noopener') // mở trước khi await, nếu không sẽ bị chặn popup
    try {
      await navigator.clipboard.writeText(text.current.value)
    } catch {
      text.current.select() // không có HTTPS thì trình duyệt không cho dùng navigator.clipboard
      document.execCommand('copy')
    }
    feedback.success('Đã sao chép tin nhắn, dán vào khung chat Zalo để gửi.')
    onClose()
  }

  return (
    <Dialog title={`Nhắn Zalo cho ${order.recipientName}`} onClose={onClose}>
      <div className="dialog-body">
        <Field label="Tin nhắn" hint={`Mở khung chat với số ${order.phone}, bạn dán tin nhắn rồi gửi.`} wide>
          <textarea ref={text} rows={7} defaultValue={messageFor(order)} />
        </Field>
      </div>
      <div className="dialog-foot">
        <button type="button" className="btn btn-ghost" onClick={onClose}>
          Đóng
        </button>
        <button type="button" className="btn btn-primary" onClick={send}>
          Sao chép và mở Zalo
        </button>
      </div>
    </Dialog>
  )
}
