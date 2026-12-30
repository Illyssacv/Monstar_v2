import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { ArrowDown, ArrowRight, CalendarHeart, PackageOpen, PhoneCall, ShoppingCart, Truck } from 'lucide-react'
import { HeroCat } from '../components/HeroCat'
import { ProductCard } from '../components/ProductCard'
import { useAccount } from '../lib/account'
import { api } from '../lib/api'
import { fold, money } from '../lib/format'
import { fromPrice } from '../lib/pets'
import { useShop } from '../lib/shop'

const STEPS = [
  { icon: ShoppingCart, tone: 'blue', title: 'Bạn đặt trên web', text: 'Chọn món, để lại tên, số điện thoại và địa chỉ.' },
  { icon: PhoneCall, tone: 'mint', title: 'Cửa hàng gọi xác nhận', text: 'Kiểm lại đơn với bạn rồi mới gói hàng.' },
  { icon: PackageOpen, tone: 'peach', title: 'Giao tới nhà, nhận rồi mới trả tiền', text: 'Tiền mặt hoặc quét mã chuyển khoản lúc nhận hàng.' },
]

export default function HomePage() {
  const { products, petServices, categories, error, fee, freeFrom } = useShop()
  const [params, setParams] = useSearchParams()
  const q = params.get('q') ?? ''
  const best = params.get('category') === 'best'
  const categoryId = Number(params.get('category')) || null

  const accountId = useAccount().account?.id
  const [boughtIds, setBoughtIds] = useState<{ accountId: number; ids: number[] } | null>(null)
  useEffect(() => {
    if (accountId) api.get<number[]>('/shop/account/products').then((ids) => setBoughtIds({ accountId, ids }), () => undefined)
  }, [accountId])
  // Món khách từng mua còn bán; đang tìm hoặc lọc thì không chen vào kết quả
  const bought =
    boughtIds && boughtIds.accountId === accountId && !categoryId && !best
      ? boughtIds.ids.flatMap((id) => products?.find((p) => p.id === id && p.available > 0) ?? []).slice(0, 4)
      : []

  const words = fold(q).split(/\s+/).filter(Boolean)
  const found = products
    ?.filter((p) => (best ? p.bestSeller : !categoryId || p.categoryId === categoryId))
    .filter((p) => {
      const text = fold(`${p.name} ${p.categoryName}`)
      return words.every((w) => text.includes(w))
    })
    // Hàng còn bán lên trước, giữ thứ tự tên của API
    .sort((a, b) => Number(b.available > 0) - Number(a.available > 0))

  function pick(id: number | 'best' | null) {
    setParams((prev) => {
      const next = new URLSearchParams(prev)
      if (id) next.set('category', String(id))
      else next.delete('category')
      return next
    })
  }

  const heading = categories.find((c) => c.id === categoryId)?.name ?? (best ? 'Bán chạy' : 'Đang bán')

  return (
    <>
      <title>Mon Staring – Đồ dùng cho thú cưng</title>
      {!q && (
        <>
          <section className="hero">
            <div className="hero-text">
              <h1>
                Bé nhà bạn
                <br />
                <span className="swash">
                  đang cần gì?
                  <svg viewBox="0 0 300 18" preserveAspectRatio="none" aria-hidden="true">
                    <path d="M2 13C70 4 180 1 297 7 210 6 110 9 8 17 3 17 0 15 2 13Z" />
                  </svg>
                </span>
              </h1>
              <p>Hạt, pate, đồ chơi và đồ vệ sinh cho chó mèo. Đặt trên web, cửa hàng gọi xác nhận trước khi giao.</p>
              <div className="hero-actions">
                <a href="#san-pham" className="btn btn-main btn-large">
                  Xem sản phẩm
                  <ArrowDown size={18} aria-hidden="true" />
                </a>
                <a href="#dat-hang" className="btn btn-quiet btn-large">
                  Cách đặt hàng
                  <ArrowRight size={18} aria-hidden="true" />
                </a>
              </div>
            </div>
            <HeroCat />
          </section>
          {freeFrom !== null && fee !== null && fee > 0 && (
            <section className="banner">
              <Truck size={44} strokeWidth={1.6} aria-hidden="true" />
              <div>
                <h2>Miễn phí giao từ {money(freeFrom)}</h2>
                <p>Đơn nhỏ hơn thì phí giao đồng giá {money(fee)}, thanh toán khi nhận hàng.</p>
              </div>
            </section>
          )}
          {petServices && petServices.services.length > 0 && (
            <section className="banner banner-services">
              <CalendarHeart size={44} strokeWidth={1.6} aria-hidden="true" />
              <div>
                <h2>Tắm, cắt tỉa và khách sạn cho bé</h2>
                <p>
                  Từ {money(fromPrice(petServices.services))}. {petServices.bookable ? 'Chọn giờ còn trống ngay trên web.' : 'Gọi cửa hàng để đặt lịch.'}
                </p>
              </div>
              <Link to="/booking" className="btn btn-main btn-large">
                {petServices.bookable ? 'Đặt lịch' : 'Xem bảng giá'}
              </Link>
            </section>
          )}
          {bought.length > 0 && (
            <section>
              <h2 className="row-title">Mua lại</h2>
              <ul className="grid">
                {bought.map((p) => (
                  <ProductCard key={p.id} product={p} />
                ))}
              </ul>
            </section>
          )}
        </>
      )}

      <div id="san-pham" className="list-head">
        <h2>
          {q ? `${heading}: “${q}”` : heading} {found && <span className="count">{found.length}</span>}
        </h2>
        <div className="chips" role="group" aria-label="Danh mục">
          <button type="button" aria-pressed={categoryId === null && !best} onClick={() => pick(null)}>
            Tất cả
          </button>
          {products?.some((p) => p.bestSeller) && (
            <button type="button" aria-pressed={best} onClick={() => pick('best')}>
              Bán chạy
            </button>
          )}
          {categories.map((c) => (
            <button key={c.id} type="button" aria-pressed={c.id === categoryId} onClick={() => pick(c.id)}>
              {c.name}
            </button>
          ))}
        </div>
      </div>

      {!products && !error && <p className="empty">Đang tải sản phẩm...</p>}
      {products && found?.length === 0 && (
        <p className="empty">
          {products.length === 0 ? 'Cửa hàng chưa bày sản phẩm nào.' : 'Chưa tìm thấy món nào. Bạn thử từ khóa ngắn hơn nhé.'}
        </p>
      )}
      <ul className="grid">
        {found?.map((p) => (
          <ProductCard key={p.id} product={p} />
        ))}
      </ul>

      <section id="dat-hang" className="how">
        <div>
          <h2>Đặt hàng không cần tài khoản</h2>
          <p>Đặt xong bạn nhận một đường link để xem đơn tới đâu. Cửa hàng chưa xác nhận thì bạn tự hủy được.</p>
        </div>
        <ol>
          {STEPS.map(({ icon: Icon, tone, title, text }) => (
            <li key={title}>
              <span className="how-icon" style={{ background: `var(--tone-${tone})` }}>
                <Icon size={26} aria-hidden="true" />
              </span>
              <div>
                <strong>{title}</strong>
                <span>{text}</span>
              </div>
            </li>
          ))}
        </ol>
      </section>
    </>
  )
}
