import { useEffect, useEffectEvent, useRef } from 'react'
import { createPortal } from 'react-dom'
import type { ShopInfo } from '../api/types'
import { dateTime, money, number } from '../lib/format'
import type { Receipt } from '../lib/receipt'

const PX_PER_MM = 96 / 25.4

/** Mở hộp thoại in với hóa đơn đúng khổ giấy máy in nhiệt, xong thì gọi `onDone`. */
export function PrintReceipt({ receipt: r, shop, onDone }: { receipt: Receipt; shop: ShopInfo; onDone: () => void }) {
  const paper = useRef<HTMLDivElement>(null)
  const width = shop.receiptWidthMm
  const done = useEffectEvent(onDone)

  useEffect(() => {
    const page = document.createElement('style')
    const finish = () => done()

    async function print(node: HTMLDivElement) {
      await Promise.all([document.fonts.ready, ...Array.from(node.querySelectorAll('img'), (img) => img.decode())])
      if (cancelled) return
      // Giấy cuộn không có chiều dài cố định, nên đo nội dung rồi đặt trang vừa đúng
      const height = Math.ceil(node.offsetHeight / PX_PER_MM) + 2
      page.textContent = `@page { size: ${width}mm ${height}mm; margin: 0 }`
      document.head.append(page)
      window.addEventListener('afterprint', finish, { once: true })
      window.print()
    }

    let cancelled = false
    const timer = setTimeout(() => paper.current && void print(paper.current))
    return () => {
      cancelled = true
      clearTimeout(timer)
      window.removeEventListener('afterprint', finish)
      page.remove()
    }
  }, [width])

  return createPortal(
    <div ref={paper} className="receipt" style={{ width: `${width}mm` }}>
      <header>
        <strong className="receipt-shop">{shop.name}</strong>
        {shop.address && <div>{shop.address}</div>}
        {shop.phone && <div>ĐT: {shop.phone}</div>}
      </header>
      <h1>{r.title}</h1>
      <div>Số: {r.code}</div>
      <div>Ngày: {dateTime(r.createdAt)}</div>
      {r.people.map(([label, value]) => (
        <div key={label}>
          {label}: {value}
        </div>
      ))}
      <ul>
        {r.items.map((i) => (
          <li key={i.productId}>
            {i.productName}
            <div className="receipt-row">
              <span>
                {number(i.quantity)} × {money(i.unitPrice)}
              </span>
              <span>{money(i.subtotal)}</span>
            </div>
            {i.returnedQuantity > 0 && <div>Đã trả lại {number(i.returnedQuantity)}</div>}
          </li>
        ))}
      </ul>
      {r.totals.map(([label, amount]) => (
        <div key={label} className="receipt-row">
          <span>{label}</span>
          <span>{money(amount)}</span>
        </div>
      ))}
      <div className="receipt-row receipt-total">
        <span>{r.finalLabel}</span>
        <span>{money(r.finalAmount)}</span>
      </div>
      {r.note && <div>Ghi chú: {r.note}</div>}
      {r.qr && (
        <div className="receipt-qr">
          <img src={`data:image/png;base64,${r.qr.image}`} alt="" />
          <div>
            {r.qr.bankName} {r.qr.accountNumber}
          </div>
          <div>Nội dung: {r.qr.code}</div>
        </div>
      )}
      <footer>Cảm ơn quý khách!</footer>
    </div>,
    document.body,
  )
}
