import { useId, type ReactNode } from 'react'
import { fold } from '../lib/format'
import type { Product } from '../lib/types'

/**
 * Hình minh họa cho sản phẩm chưa có ảnh. Chọn theo tên trước, rồi tới danh mục; từ khóa viết không dấu.
 * Muốn thêm hình: vẽ trong khung 320 × 240, đáy vật ở y ≈ 204, rồi thêm một dòng vào đây.
 */
const ARTS: [RegExp, (props: ArtProps) => ReactNode][] = [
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

interface ArtProps {
  id: string
  /** Khối lượng hoặc dung tích in trên nhãn, lấy từ tên sản phẩm. */
  size: string
}

export function ProductArt({ product }: { product: Product }) {
  const id = useId()
  const name = fold(product.name)
  const find = (text: string) => ARTS.find(([pattern]) => pattern.test(text))?.[1]
  const draw = find(name) ?? find(fold(product.categoryName)) ?? catFoodBag
  const size = product.name.match(/\d+([.,]\d+)?\s?(kg|g|ml|l)\b/i)?.[0] ?? ''
  return (
    <svg viewBox="0 0 320 240" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
      <radialGradient id={`${id}floor`}>
        <stop offset="0" style={{ stopColor: 'var(--floor)' }} />
        <stop offset="1" style={{ stopColor: 'var(--floor)', stopOpacity: 0 }} />
      </radialGradient>
      <ellipse cx="160" cy="203" rx="92" ry="13" fill={`url(#${id}floor)`} />
      {draw({ id, size })}
    </svg>
  )
}

function ball({ id }: ArtProps) {
  return (
    <>
      <radialGradient id={`${id}a`} cx="36%" cy="30%" r="78%">
        <stop offset="0%" stopColor="#E9FFF0" />
        <stop offset="28%" stopColor="#9AF0BF" />
        <stop offset="68%" stopColor="#3FB884" />
        <stop offset="100%" stopColor="#1B6B4C" />
      </radialGradient>
      <radialGradient id={`${id}b`} >
        <stop offset="0%" stopColor="#7DF0B4" stopOpacity="0.38" />
        <stop offset="100%" stopColor="#7DF0B4" stopOpacity="0" />
      </radialGradient>
      <circle cx="160" cy="132" fill={`url(#${id}b)`} r="92" />
      <circle cx="160" cy="138" fill={`url(#${id}a)`} r="62" />
      <g fill="none" stroke="#F4FFF8" strokeLinecap="round" strokeOpacity="0.75" strokeWidth="5">
        <path d="M112 99 C140 116 142 160 116 181" />
        <path d="M208 99 C180 116 178 160 204 181" />
      </g>
      <ellipse cx="138" cy="102" fill="#fff" fillOpacity="0.5" rx="15" ry="8" transform="rotate(-32 138 102)" />
    </>
  )
}

function litterBag({ id, size }: ArtProps) {
  return (
    <>
      <linearGradient id={`${id}a`} x1="0" x2="1" y1="0" y2="0">
        <stop offset="0%" stopColor="#435A37" />
        <stop offset="18%" stopColor="#7F9F68" />
        <stop offset="42%" stopColor="#B9CFA0" />
        <stop offset="72%" stopColor="#7F9F68" />
        <stop offset="100%" stopColor="#435A37" />
      </linearGradient>
      <linearGradient id={`${id}b`} x1="0" x2="0" y1="0" y2="1">
        <stop offset="0%" stopColor="#FFFFFF" stopOpacity="0.2" />
        <stop offset="100%" stopColor="#FFFFFF" stopOpacity="0" />
      </linearGradient>
      <path d="M111.0 66 L209.0 66 L211.0 82 C220.0 118 220.0 164 213.0 200 C194.0 207 126.0 207 107.0 200 C100.0 164 100.0 118 109.0 82 Z" fill={`url(#${id}a)`} />
      <path d="M111.0 66 L209.0 66 L211.0 82 L109.0 82 Z" fill={`url(#${id}b)`} />
      <path d="M109.0 82 L211.0 82" stroke="#000" strokeOpacity="0.25" strokeWidth="1.2" />
      <rect fill="#FBF8EF" height="76" rx="12" width="82" x="119.0" y="110" />
      <g transform="translate(160 140) scale(1.12)">
        <path d="M0 -15 C8 -5 12 1 12 6 A12 12 0 0 1 -12 6 C-12 1 -8 -5 0 -15 Z" fill="#4B6540" />
      </g>
      <text fill="#4B6540" fontSize="12" fontWeight="700" textAnchor="middle" x="160" y="176">{size}
      </text>
    </>
  )
}

function catFoodBag({ id, size }: ArtProps) {
  return (
    <>
      <linearGradient id={`${id}a`} x1="0" x2="1" y1="0" y2="0">
        <stop offset="0%" stopColor="#134E4D" />
        <stop offset="18%" stopColor="#2F8F8A" />
        <stop offset="42%" stopColor="#7FD0C8" />
        <stop offset="72%" stopColor="#2F8F8A" />
        <stop offset="100%" stopColor="#134E4D" />
      </linearGradient>
      <linearGradient id={`${id}b`} x1="0" x2="0" y1="0" y2="1">
        <stop offset="0%" stopColor="#FFFFFF" stopOpacity="0.2" />
        <stop offset="100%" stopColor="#FFFFFF" stopOpacity="0" />
      </linearGradient>
      <path d="M118.0 54 L202.0 54 L204.0 70 C213.0 106 213.0 164 206.0 200 C187.0 207 133.0 207 114.0 200 C107.0 164 107.0 106 116.0 70 Z" fill={`url(#${id}a)`} />
      <path d="M118.0 54 L202.0 54 L204.0 70 L116.0 70 Z" fill={`url(#${id}b)`} />
      <path d="M116.0 70 L204.0 70" stroke="#000" strokeOpacity="0.25" strokeWidth="1.2" />
      <rect fill="#F2FBF8" height="76" rx="12" width="68" x="126.0" y="98" />
      <g transform="translate(160 128) scale(1.12)">
        <g fill="none" stroke="#1B6664" strokeLinecap="round" strokeLinejoin="round" strokeWidth="2.6">
          <path d="M-13 -13 L-7 -9 C-3 -10.5 3 -10.5 7 -9 L13 -13 L14 2 C13 11 7 15 0 15 C-7 15 -13 11 -14 2 Z" />
          <path d="M-2 6 L2 6 L0 8 Z M-5.5 0 L-5.5 0.2 M5.5 0 L5.5 0.2" />
        </g>
      </g>
      <text fill="#1B6664" fontSize="12" fontWeight="700" textAnchor="middle" x="160" y="164">{size}
      </text>
    </>
  )
}

function dogFoodBag({ id, size }: ArtProps) {
  return (
    <>
      <linearGradient id={`${id}a`} x1="0" x2="1" y1="0" y2="0">
        <stop offset="0%" stopColor="#661F14" />
        <stop offset="18%" stopColor="#B8432F" />
        <stop offset="42%" stopColor="#F0A08A" />
        <stop offset="72%" stopColor="#B8432F" />
        <stop offset="100%" stopColor="#661F14" />
      </linearGradient>
      <linearGradient id={`${id}b`} x1="0" x2="0" y1="0" y2="1">
        <stop offset="0%" stopColor="#FFFFFF" stopOpacity="0.2" />
        <stop offset="100%" stopColor="#FFFFFF" stopOpacity="0" />
      </linearGradient>
      <path d="M109.0 44 L211.0 44 L213.0 60 C222.0 96 222.0 164 215.0 200 C196.0 207 124.0 207 105.0 200 C98.0 164 98.0 96 107.0 60 Z" fill={`url(#${id}a)`} />
      <path d="M109.0 44 L211.0 44 L213.0 60 L107.0 60 Z" fill={`url(#${id}b)`} />
      <path d="M107.0 60 L213.0 60" stroke="#000" strokeOpacity="0.25" strokeWidth="1.2" />
      <rect fill="#FFF6EC" height="76" rx="12" width="86" x="117.0" y="88" />
      <g transform="translate(160 118) scale(1.12)">
        <g fill="none" stroke="#8E2F1F" strokeLinecap="round" strokeLinejoin="round" strokeWidth="2.6">
          <path d="M-11 -9 C-18 -14 -21 -4 -17 3 M11 -9 C18 -14 21 -4 17 3 M-12 -8 C-6 -12 6 -12 12 -8 C15 4 11 15 0 15 C-11 15 -15 4 -12 -8 Z" />
          <path d="M-2.5 5 L2.5 5 L0 7.5 Z M-5.5 -1 L-5.5 -0.8 M5.5 -1 L5.5 -0.8" />
        </g>
      </g>
      <text fill="#8E2F1F" fontSize="12" fontWeight="700" textAnchor="middle" x="160" y="154">{size}
      </text>
    </>
  )
}

function pateCan({ id, size }: ArtProps) {
  return (
    <>
      <linearGradient id={`${id}a`} x1="0" x2="1" y1="0" y2="0">
        <stop offset="0%" stopColor="#6E2A1C" />
        <stop offset="20%" stopColor="#B24A30" />
        <stop offset="45%" stopColor="#E07A55" />
        <stop offset="75%" stopColor="#A9432B" />
        <stop offset="100%" stopColor="#5E2216" />
      </linearGradient>
      <linearGradient id={`${id}b`} x1="0" x2="1" y1="0" y2="0">
        <stop offset="0%" stopColor="#7D6A48" />
        <stop offset="30%" stopColor="#E8D3A2" />
        <stop offset="50%" stopColor="#FFF3D2" />
        <stop offset="75%" stopColor="#C9AE74" />
        <stop offset="100%" stopColor="#6F5C3B" />
      </linearGradient>
      <path d="M96 116 L96 190 C96 210 224 210 224 190 L224 116 Z" fill={`url(#${id}a)`} />
      <path d="M96 184 L96 192 C96 212 224 212 224 192 L224 184 C224 204 96 204 96 184 Z" fill={`url(#${id}b)`} />
      <ellipse cx="160" cy="116" fill={`url(#${id}b)`} rx="66" ry="19" />
      <ellipse cx="160" cy="115" fill="#B79B63" rx="57" ry="14.5" />
      <ellipse cx="160" cy="116.5" fill="#D9C08A" rx="52" ry="12" />
      <path d="M160 106 C174 106 180 111 176 116 C172 120 150 120 148 114 C147 110 152 106 160 106 Z" fill="none" stroke="#8E7645" strokeWidth="3.4" />
      <rect fill="#FFF4E4" height="46" rx="10" width="88" x="116" y="144" />
      <g transform="translate(140 167) scale(0.8)">
        <g fill="none" stroke="#8A3420" strokeLinecap="round" strokeLinejoin="round" strokeWidth="2.6">
          <path d="M-11 -9 C-18 -14 -21 -4 -17 3 M11 -9 C18 -14 21 -4 17 3 M-12 -8 C-6 -12 6 -12 12 -8 C15 4 11 15 0 15 C-11 15 -15 4 -12 -8 Z" />
          <path d="M-2.5 5 L2.5 5 L0 7.5 Z M-5.5 -1 L-5.5 -0.8 M5.5 -1 L5.5 -0.8" />
        </g>
      </g>
      <text fill="#8A3420" fontSize="12" fontWeight="700" textAnchor="middle" x="179" y="171">{size}
      </text>
    </>
  )
}

function treatSticks({ id }: ArtProps) {
  return (
    <>
      <linearGradient id={`${id}a`} x1="0" x2="1" y1="0" y2="0">
        <stop offset="0%" stopColor="#A65C12" />
        <stop offset="30%" stopColor="#F09A3A" />
        <stop offset="52%" stopColor="#FFD08A" />
        <stop offset="78%" stopColor="#F09A3A" />
        <stop offset="100%" stopColor="#A65C12" />
      </linearGradient>
      <linearGradient id={`${id}b`} x1="0" x2="1" y1="0" y2="0">
        <stop offset="0%" stopColor="#9A3044" />
        <stop offset="30%" stopColor="#E8697A" />
        <stop offset="52%" stopColor="#FFB3B8" />
        <stop offset="78%" stopColor="#E8697A" />
        <stop offset="100%" stopColor="#9A3044" />
      </linearGradient>
      <linearGradient id={`${id}c`} x1="0" x2="1" y1="0" y2="0">
        <stop offset="0%" stopColor="#9A7412" />
        <stop offset="30%" stopColor="#E9BE45" />
        <stop offset="52%" stopColor="#FFE59A" />
        <stop offset="78%" stopColor="#E9BE45" />
        <stop offset="100%" stopColor="#9A7412" />
      </linearGradient>
      <linearGradient id={`${id}d`} x1="0" x2="1" y1="0" y2="0">
        <stop offset="0%" stopColor="#28657E" />
        <stop offset="30%" stopColor="#62AFCB" />
        <stop offset="52%" stopColor="#B9E3F2" />
        <stop offset="78%" stopColor="#62AFCB" />
        <stop offset="100%" stopColor="#28657E" />
      </linearGradient>
      <g transform="rotate(-21 124 210)">
        <path d="M113 78 L135 78 L137 196 C132 203 116 203 111 196 Z" fill={`url(#${id}a)`} />
        <rect fill="#fff" fillOpacity="0.28" height="11" width="22" x="113" y="78" />
        <rect fill="#FFF9EF" height="44" rx="6" width="17" x="115.5" y="116" />
        <g transform="translate(124 138) scale(0.42)">
          <g fill="none" stroke="#A65C12" strokeLinecap="round" strokeLinejoin="round" strokeWidth="2.6">
            <path d="M-13 -13 L-7 -9 C-3 -10.5 3 -10.5 7 -9 L13 -13 L14 2 C13 11 7 15 0 15 C-7 15 -13 11 -14 2 Z" />
            <path d="M-2 6 L2 6 L0 8 Z M-5.5 0 L-5.5 0.2 M5.5 0 L5.5 0.2" />
          </g>
        </g>
      </g>
      <g transform="rotate(-7 148 210)">
        <path d="M137 78 L159 78 L161 196 C156 203 140 203 135 196 Z" fill={`url(#${id}b)`} />
        <rect fill="#fff" fillOpacity="0.28" height="11" width="22" x="137" y="78" />
        <rect fill="#FFF9EF" height="44" rx="6" width="17" x="139.5" y="116" />
        <g transform="translate(148 138) scale(0.42)">
          <g fill="none" stroke="#9A3044" strokeLinecap="round" strokeLinejoin="round" strokeWidth="2.6">
            <path d="M-13 -13 L-7 -9 C-3 -10.5 3 -10.5 7 -9 L13 -13 L14 2 C13 11 7 15 0 15 C-7 15 -13 11 -14 2 Z" />
            <path d="M-2 6 L2 6 L0 8 Z M-5.5 0 L-5.5 0.2 M5.5 0 L5.5 0.2" />
          </g>
        </g>
      </g>
      <g transform="rotate(7 172 210)">
        <path d="M161 78 L183 78 L185 196 C180 203 164 203 159 196 Z" fill={`url(#${id}c)`} />
        <rect fill="#fff" fillOpacity="0.28" height="11" width="22" x="161" y="78" />
        <rect fill="#FFF9EF" height="44" rx="6" width="17" x="163.5" y="116" />
        <g transform="translate(172 138) scale(0.42)">
          <g fill="none" stroke="#9A7412" strokeLinecap="round" strokeLinejoin="round" strokeWidth="2.6">
            <path d="M-13 -13 L-7 -9 C-3 -10.5 3 -10.5 7 -9 L13 -13 L14 2 C13 11 7 15 0 15 C-7 15 -13 11 -14 2 Z" />
            <path d="M-2 6 L2 6 L0 8 Z M-5.5 0 L-5.5 0.2 M5.5 0 L5.5 0.2" />
          </g>
        </g>
      </g>
      <g transform="rotate(21 196 210)">
        <path d="M185 78 L207 78 L209 196 C204 203 188 203 183 196 Z" fill={`url(#${id}d)`} />
        <rect fill="#fff" fillOpacity="0.28" height="11" width="22" x="185" y="78" />
        <rect fill="#FFF9EF" height="44" rx="6" width="17" x="187.5" y="116" />
        <g transform="translate(196 138) scale(0.42)">
          <g fill="none" stroke="#28657E" strokeLinecap="round" strokeLinejoin="round" strokeWidth="2.6">
            <path d="M-13 -13 L-7 -9 C-3 -10.5 3 -10.5 7 -9 L13 -13 L14 2 C13 11 7 15 0 15 C-7 15 -13 11 -14 2 Z" />
            <path d="M-2 6 L2 6 L0 8 Z M-5.5 0 L-5.5 0.2 M5.5 0 L5.5 0.2" />
          </g>
        </g>
      </g>
    </>
  )
}

function bottle({ id, size }: ArtProps) {
  return (
    <>
      <linearGradient id={`${id}a`} x1="0" x2="1" y1="0" y2="0">
        <stop offset="0%" stopColor="#3E4C7A" />
        <stop offset="22%" stopColor="#6E82BD" />
        <stop offset="45%" stopColor="#A9B9E6" />
        <stop offset="75%" stopColor="#6377B0" />
        <stop offset="100%" stopColor="#36426B" />
      </linearGradient>
      <linearGradient id={`${id}b`} x1="0" x2="1" y1="0" y2="0">
        <stop offset="0%" stopColor="#B9B2A6" />
        <stop offset="45%" stopColor="#FFFDF8" />
        <stop offset="100%" stopColor="#A29A8D" />
      </linearGradient>
      <path d="M152 62 L152 46 C152 40 156 38 162 38 L188 38 C193 38 195 41 194 46 L192 50 L172 50 L172 62 Z" fill={`url(#${id}b)`} />
      <rect fill={`url(#${id}b)`} height="16" rx="4" width="40" x="142" y="62" />
      <path d="M140 78 L184 78 C202 82 208 92 208 106 L208 188 C208 202 202 206 190 206 L134 206 C122 206 116 202 116 188 L116 106 C116 92 122 82 140 78 Z" fill={`url(#${id}a)`} />
      <rect fill="#F7F8FF" height="70" rx="12" width="66" x="129" y="114" />
      <path d="M162 126 C169 135 173 140 173 146 A11 11 0 0 1 151 146 C151 140 155 135 162 126 Z" fill="#6E82BD" />
      <text fill="#3E4C7A" fontSize="12" fontWeight="700" textAnchor="middle" x="162" y="175">{size}
      </text>
    </>
  )
}

function collar({ id }: ArtProps) {
  return (
    <>
      <linearGradient id={`${id}a`} x1="0" x2="0" y1="0" y2="1">
        <stop offset="0%" stopColor="#C98A52" />
        <stop offset="50%" stopColor="#9A5F30" />
        <stop offset="100%" stopColor="#5E3516" />
      </linearGradient>
      <linearGradient id={`${id}b`} x1="0" x2="1" y1="0" y2="1">
        <stop offset="0%" stopColor="#FFF0C4" />
        <stop offset="55%" stopColor="#D3A94E" />
        <stop offset="100%" stopColor="#8A6722" />
      </linearGradient>
      <ellipse cx="160" cy="122" fill="none" rx="78" ry="48" stroke="#4A2A12" strokeWidth="22" />
      <ellipse cx="160" cy="118" fill="none" rx="78" ry="48" stroke={`url(#${id}a)`} strokeWidth="20" />
      <ellipse cx="160" cy="118" fill="none" rx="78" ry="48" stroke="#F0C79A" strokeDasharray="5 6" strokeOpacity="0.55" strokeWidth="1.5" />
      <rect fill="none" height="32" rx="5" stroke={`url(#${id}b)`} strokeWidth="6" width="30" x="98" y="141" transform="rotate(26 113 157)" />
      <circle cx="166" cy="180" fill="none" r="6" stroke={`url(#${id}b)`} strokeWidth="3.5" />
      <circle cx="166" cy="201" fill={`url(#${id}b)`} r="16" />
      <g transform="translate(166 201) scale(0.52)">
        <g fill="none" stroke="#6B4B12" strokeLinecap="round" strokeLinejoin="round" strokeWidth="2.6">
          <path d="M-13 -13 L-7 -9 C-3 -10.5 3 -10.5 7 -9 L13 -13 L14 2 C13 11 7 15 0 15 C-7 15 -13 11 -14 2 Z" />
          <path d="M-2 6 L2 6 L0 8 Z M-5.5 0 L-5.5 0.2 M5.5 0 L5.5 0.2" />
        </g>
      </g>
    </>
  )
}
