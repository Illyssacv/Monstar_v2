import { Star } from 'lucide-react'

/** Điểm trung bình kèm số đánh giá, dùng trên thẻ và trang sản phẩm. */
export function Rating({ value, count }: { value: number; count: number }) {
  return (
    <span className="rating" aria-label={`${value.toLocaleString('vi-VN')} trên 5 sao, ${count} đánh giá`}>
      <Star size={16} aria-hidden="true" />
      <b>{value.toLocaleString('vi-VN')}</b>
      <span>({count})</span>
    </span>
  )
}

/** Năm ngôi sao của một đánh giá. */
export function Stars({ value }: { value: number }) {
  return (
    <span className="stars" role="img" aria-label={`${value} trên 5 sao`}>
      {[1, 2, 3, 4, 5].map((n) => (
        <Star key={n} size={16} className={n <= value ? 'is-on' : ''} aria-hidden="true" />
      ))}
    </span>
  )
}
