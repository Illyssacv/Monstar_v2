import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router'
import { Banknote, CalendarDays, ChartColumn, Clock, Globe, Megaphone, PackageCheck, PawPrint, Plane, Star, Warehouse, type LucideIcon } from 'lucide-react'
import { api, errorMessage } from '../api/client'
import { refresh } from '../api/live'
import type { Inbox, InboxKind, InboxMessage } from '../api/types'
import { useApi } from '../api/useApi'
import { useAuth } from '../auth/AuthContext'
import { useFeedback } from '../components/FeedbackContext'
import { NoticeDialog } from '../components/staff/NoticeDialog'
import { Card, LoadError, PageHeader } from '../components/ui'
import { clock, dateTime } from '../lib/format'

const ICONS: Record<InboxKind, LucideIcon> = {
  ORDER: Globe,
  LEAVE: Plane,
  SCHEDULE: CalendarDays,
  ATTENDANCE: Clock,
  CASH: Banknote,
  REPORT: ChartColumn,
  NOTICE: Megaphone,
  PACKING: PackageCheck,
  STOCK: Warehouse,
  REVIEW: Star,
  SERVICE: PawPrint,
}

/** Hộp thư riêng của người đang đăng nhập: mã vào ca, hoạt động mới, báo cáo ngày và thông báo của quản lý. */
export default function InboxPage() {
  const navigate = useNavigate()
  const feedback = useFeedback()
  const isManager = useAuth().can('MANAGER')
  const [writing, setWriting] = useState(false)
  const inbox = useApi<Inbox>('/inbox', { live: ['inbox'] })
  const { code, messages = [] } = inbox.data ?? {}
  const expiresAt = code?.expiresAt
  useEffect(() => {
    if (!expiresAt) return
    const timer = setTimeout(() => refresh('inbox'), Math.max(0, Date.parse(expiresAt) - Date.now()) + 500) // hết hạn thì ẩn mã
    return () => clearTimeout(timer)
  }, [expiresAt])
  const hasUnread = messages.some((m) => !m.read)

  async function markRead(path: string, body?: object) {
    try {
      await api.post(path, body)
      refresh('inbox')
    } catch (err) {
      feedback.error(errorMessage(err))
    }
  }

  function open(m: InboxMessage) {
    if (!m.read) markRead(`/inbox/${m.id}/read`)
    if (m.link) navigate(m.link)
  }

  return (
    <>
      <PageHeader title="Hộp thư">
        {hasUnread && (
          <button type="button" className="btn btn-ghost" onClick={() => markRead('/inbox/read', { lastId: messages[0]?.id })}>
            Đánh dấu đã đọc hết
          </button>
        )}
        {isManager && (
          <button type="button" className="btn btn-primary" onClick={() => setWriting(true)}>
            <Megaphone size={16} aria-hidden="true" />
            Tạo thông báo
          </button>
        )}
      </PageHeader>
      <LoadError of={inbox} />
      {code && (
        <Card title="Mã vào ca của bạn">
          <div className="inbox-code">
            <b>{code.value}</b>
            <span className="muted">Dùng được tới {clock(code.expiresAt)}. Nếu bạn không yêu cầu mã này, đừng đưa cho ai.</span>
          </div>
        </Card>
      )}
      {inbox.data && messages.length === 0 && <p className="empty">Chưa có thư nào</p>}
      <ul className="inbox">
        {messages.map((m) => {
          const Icon = ICONS[m.kind]
          return (
            <li key={m.id}>
              <button type="button" className={`inbox-item ${m.read ? '' : 'unread'}`} onClick={() => open(m)}>
                <Icon size={18} aria-hidden="true" />
                <span className="inbox-title">
                  {m.title}
                  {!m.read && <span className="badge badge-warn">Mới</span>}
                </span>
                <span className="small">{dateTime(m.createdAt)}</span>
                {m.sender && <span className="inbox-body small">{m.sender} gửi</span>}
                {m.body && <span className="inbox-body">{m.body}</span>}
              </button>
            </li>
          )
        })}
      </ul>
      {writing && <NoticeDialog onClose={() => setWriting(false)} />}
    </>
  )
}
