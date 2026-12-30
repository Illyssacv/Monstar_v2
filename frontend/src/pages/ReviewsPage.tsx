import { api, errorMessage } from '../api/client'
import type { Review } from '../api/types'
import { useApi } from '../api/useApi'
import { DataTable } from '../components/DataTable'
import { useFeedback } from '../components/FeedbackContext'
import { Badge, LoadError, PageHeader } from '../components/ui'
import { dateTime } from '../lib/format'

/** Đánh giá của khách trên web bán hàng: xem và ẩn những cái không phù hợp (Manager). */
export default function ReviewsPage() {
  const feedback = useFeedback()
  const reviews = useApi<Review[]>('/reviews', { live: ['products'] })

  async function setHidden(r: Review, hidden: boolean) {
    try {
      await api.put(`/reviews/${r.id}/hidden`, { hidden })
      feedback.success(hidden ? 'Đã ẩn khỏi web khách' : 'Đã hiện lại trên web khách')
    } catch (err) {
      feedback.error(errorMessage(err))
    }
    reviews.reload()
  }

  return (
    <>
      <PageHeader title="Đánh giá" />
      <LoadError of={reviews} />
      <DataTable
        rows={reviews.data}
        loading={reviews.loading}
        empty="Chưa có đánh giá nào"
        columns={[
          { header: 'Sản phẩm', cell: (r) => <span className="strong">{r.productName}</span> },
          { header: 'Số sao', cell: (r) => `${r.rating} / 5`, nowrap: true },
          { header: 'Nhận xét', cell: (r) => r.comment },
          {
            header: 'Khách',
            nowrap: true,
            cell: (r) => (
              <>
                {r.authorName}
                <div className="muted small">{r.orderCode}</div>
              </>
            ),
          },
          { header: 'Lúc', cell: (r) => dateTime(r.createdAt), nowrap: true },
          {
            header: 'Trạng thái',
            cell: (r) => <Badge of={r.hidden ? { label: 'Đã ẩn', tone: 'neutral' } : { label: 'Đang hiện', tone: 'ok' }} />,
          },
          {
            header: 'Thao tác',
            numeric: true,
            cell: (r) => (
              <button type="button" className="btn btn-ghost btn-small" onClick={() => setHidden(r, !r.hidden)}>
                {r.hidden ? 'Hiện lại' : 'Ẩn'}
              </button>
            ),
          },
        ]}
      />
    </>
  )
}
