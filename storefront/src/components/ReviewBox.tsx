import { useEffect, useState, type SubmitEvent } from 'react'
import { Star } from 'lucide-react'
import { api, errorMessage } from '../lib/api'
import type { Order, Review } from '../lib/types'
import { Stars } from './Stars'

const LABELS = ['', 'Rất tệ', 'Chưa ổn', 'Tạm được', 'Hài lòng', 'Rất thích']

/** Đánh giá từng món của đơn đã giao. Món đã trả lại thì backend từ chối. */
export function ReviewBox({ order }: { order: Order }) {
  const path = `/shop/orders/${order.trackingToken}/reviews`
  const [reviews, setReviews] = useState<Review[] | null>(null)
  const [writing, setWriting] = useState<number | null>(null)

  useEffect(() => {
    api.get<Review[]>(path).then(setReviews, () => undefined) // không tải được thì ẩn khung này, đơn vẫn xem bình thường
  }, [path])
  if (!reviews) return null

  const items = order.items.filter((i) => i.quantity > (i.returnedQuantity ?? 0))
  if (items.length === 0) return null
  return (
    <section className="panel reviews-box">
      <h2>Bé nhà bạn thấy sao?</h2>
      <p className="muted">Đánh giá hiện trên trang sản phẩm với tên {order.recipientName.trim().split(/\s+/).at(-1)}, không có họ và số điện thoại.</p>
      <ul>
        {items.map((i) => {
          const mine = reviews.find((r) => r.productId === i.productId)
          return (
            <li key={i.productId}>
              <div className="review-item">
                <strong>{i.productName}</strong>
                {mine && writing !== i.productId && <Stars value={mine.rating} />}
                {writing !== i.productId && (
                  <button type="button" className="btn btn-quiet" onClick={() => setWriting(i.productId)}>
                    {mine ? 'Sửa' : 'Đánh giá'}
                  </button>
                )}
              </div>
              {mine?.comment && writing !== i.productId && <p>{mine.comment}</p>}
              {writing === i.productId && (
                <ReviewForm
                  path={path}
                  productId={i.productId}
                  old={mine}
                  onSaved={(list) => {
                    setReviews(list)
                    setWriting(null)
                  }}
                  onCancel={() => setWriting(null)}
                />
              )}
            </li>
          )
        })}
      </ul>
    </section>
  )
}

interface FormProps {
  path: string
  productId: number
  old?: Review
  onSaved: (reviews: Review[]) => void
  onCancel: () => void
}

function ReviewForm({ path, productId, old, onSaved, onCancel }: FormProps) {
  const [rating, setRating] = useState(old?.rating ?? 0)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function submit(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    const comment = String(new FormData(e.currentTarget).get('comment')).trim() || null
    setBusy(true)
    setError(null)
    try {
      onSaved(await api.post<Review[]>(path, { productId, rating, comment }))
    } catch (err) {
      setError(errorMessage(err))
      setBusy(false)
    }
  }

  return (
    <form className="form review-form" onSubmit={submit}>
      <fieldset>
        <legend className="sr-only">Số sao</legend>
        <div className="star-input">
          {[1, 2, 3, 4, 5].map((n) => (
            <label key={n} className={n <= rating ? 'is-on' : ''}>
              <input type="radio" name="rating" value={n} required checked={rating === n} onChange={() => setRating(n)} />
              <Star size={30} aria-hidden="true" />
              <span className="sr-only">
                {n} sao, {LABELS[n]}
              </span>
            </label>
          ))}
          <span className="muted">{LABELS[rating]}</span>
        </div>
      </fieldset>
      <label>
        Nhận xét (không bắt buộc)
        <textarea name="comment" rows={3} maxLength={500} defaultValue={old?.comment ?? ''} />
      </label>
      {error && (
        <div className="notice notice-error" role="alert">
          {error}
        </div>
      )}
      <div className="detail-actions">
        <button type="submit" className="btn btn-main" disabled={busy || rating === 0}>
          {busy ? 'Đang gửi...' : 'Gửi đánh giá'}
        </button>
        <button type="button" className="btn btn-quiet" onClick={onCancel}>
          Thôi
        </button>
      </div>
    </form>
  )
}
