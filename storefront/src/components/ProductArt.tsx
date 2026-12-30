import type { ReactNode } from 'react'
import { fold } from '../lib/format'
import type { Product } from '../lib/types'

interface Art {
  /** Màu nền phấn, xem --tone-* trong styles.css. */
  tone: 'peach' | 'blue' | 'mint' | 'pink' | 'yellow' | 'purple'
  /** Vẽ trong khung 250 × 172, vật nằm giữa quanh x = 127; nét viền có sẵn từ thẻ svg. */
  shapes: ReactNode
}

const dogFoodBag: Art = {
  tone: 'peach',
  shapes: (
    <>
      <path d="M84 34h86l4 18c8 34 8 62 2 92-26 8-72 8-98 0-6-30-6-58 2-92Z" fill="#FF8A5C"/>
      <path d="M80 52h94"/>
      <path d="M94 74h66v46H94Z" fill="#fff"/>
      <path d="M108 104c-7-1-8-10-2-12-3-6 6-10 9-4h24c3-6 12-2 9 4 6 2 5 11-2 12-1 6-10 5-9-2h-20c1 7-8 8-9 2Z" fill="var(--accent-bg)" strokeWidth="3"/>
    </>
  ),
}

const pateCan: Art = {
  tone: 'blue',
  shapes: (
    <>
      <path d="M70 66v62c0 20 114 20 114 0V66" fill="#5B8CFF"/>
      <path d="M86 96h82v28c-22 6-60 6-82 0Z" fill="#fff"/>
      <ellipse cx="127" cy="66" rx="57" ry="17" fill="#fff"/>
      <path d="M118 62c10-8 26-4 22 4-4 7-24 6-22-4Z" fill="var(--accent-bg)"/>
    </>
  ),
}

const catFoodBag: Art = {
  tone: 'mint',
  shapes: (
    <>
      <path d="M84 34h86l4 18c8 34 8 62 2 92-26 8-72 8-98 0-6-30-6-58 2-92Z" fill="#4FBF9F"/>
      <path d="M80 52h94"/>
      <path d="M94 74h66v46H94Z" fill="#fff"/>
      <path d="M108 97c10-14 26-14 34 0 4-6 8-9 12-9-2 6-2 12 0 18-4 0-8-3-12-9-8 14-24 14-34 0Z" fill="var(--accent-bg)" strokeWidth="3"/>
    </>
  ),
}

const treatSticks: Art = {
  tone: 'pink',
  shapes: (
    <>
      <path d="M72 44l22-6 24 96-22 6Z" fill="#FF7E8E"/>
      <path d="M116 34h22v104h-22Z" fill="var(--accent-bg)"/>
      <path d="M162 38l22 6-24 96-22-6Z" fill="#8F7BFF"/>
      <path d="M77 62l22-6M116 54h22M157 56l22 6"/>
    </>
  ),
}

const collar: Art = {
  tone: 'yellow',
  shapes: (
    <>
      <ellipse cx="127" cy="78" rx="66" ry="42" fill="none" strokeWidth="22"/>
      <ellipse cx="127" cy="78" rx="66" ry="42" fill="none" stroke="#FF7E8E" strokeWidth="13"/>
      <circle cx="127" cy="134" r="16" fill="var(--accent-bg)"/>
      <path d="M121 134h12"/>
    </>
  ),
}

const ball: Art = {
  tone: 'purple',
  shapes: (
    <>
      <circle cx="127" cy="88" r="54" fill="#7FE0A8"/>
      <path d="M88 52c26 18 28 52 4 76M166 52c-26 18-28 52-4 76"/>
      <path d="M112 48c6-3 14-4 20-3" stroke="#fff" strokeWidth="7"/>
    </>
  ),
}

const litterBag: Art = {
  tone: 'purple',
  shapes: (
    <>
      <path d="M78 42h98l6 18v78c-30 8-80 8-110 0V60Z" fill="#8F7BFF"/>
      <path d="M72 60h110"/>
      <path d="M127 76c14 16 20 24 20 34a20 20 0 0 1-40 0c0-10 6-18 20-34Z" fill="#fff"/>
    </>
  ),
}

const bottle: Art = {
  tone: 'blue',
  shapes: (
    <>
      <path d="M112 46V24h38l-6 12h-14v10" fill="#fff"/>
      <path d="M100 46h54v14h-54Z" fill="var(--accent-bg)"/>
      <path d="M96 60h62c12 6 16 14 16 26v46c0 10-6 14-14 14H94c-8 0-14-4-14-14V86c0-12 4-20 16-26Z" fill="#5B8CFF"/>
      <path d="M96 90h62v34H96Z" fill="#fff"/>
    </>
  ),
}

/** Chọn hình theo tên trước, rồi tới danh mục; từ khóa viết không dấu. Muốn thêm hình thì vẽ một `Art` rồi thêm một dòng vào đây. */
const ARTS: [RegExp, Art][] = [
  [/\bbong\b|do choi/, ball],
  [/\bcat (ve sinh|dau|dat|mua)|cat .*\d ?l\b/, litterBag],
  [/pate|hop|lon\b/, pateCan],
  [/sup|churu|banh thuong|xuong gam|snack/, treatSticks],
  [/sua tam|dau goi|xit|nuoc hoa|dung dich/, bottle],
  [/vong co|day dat|yem/, collar],
  [/meo/, catFoodBag],
  [/\bcho\b|\bcun\b/, dogFoodBag],
  [/ve sinh|tam/, bottle],
  [/phu kien/, collar],
]

/** Hình minh họa nét mực trên nền phấn cho sản phẩm chưa có ảnh. */
export function ProductArt({ product }: { product: Product }) {
  const find = (text: string) => ARTS.find(([pattern]) => pattern.test(fold(text)))?.[1]
  const { tone, shapes } = find(product.name) ?? find(product.categoryName) ?? catFoodBag
  return (
    <svg
      viewBox="0 0 250 172"
      preserveAspectRatio="xMidYMid slice"
      style={{ background: `var(--tone-${tone})` }}
      fill="none"
      stroke="var(--art-ink)"
      strokeWidth="4"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d="M44 33Q45.82 44.18 57 46Q45.82 47.82 44 59Q42.18 47.82 31 46Q42.18 44.18 44 33Z" fill="var(--art-ink)" stroke="none"/>
      <path d="M214 128Q215.96 140.04 228 142Q215.96 143.96 214 156Q212.04 143.96 200 142Q212.04 140.04 214 128Z" fill="var(--art-ink)" stroke="none"/>
      <path d="M204 34v16M196 42h16M30 132v12M24 138h12M186 24l8-12"/>
      {shapes}
    </svg>
  )
}
