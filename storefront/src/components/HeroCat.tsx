/** Chấm in trên góc thùng, to dần về bên phải: [x, y, bán kính]. */
const DOTS = [330, 342, 354, 366, 378, 390].flatMap((y, row) =>
  Array.from({ length: 5 - (row % 2) }, (_, i) => [396 + i * 12 + (row % 2) * 6, y, 1.2 + i * 0.55] as const),
)

/** Mèo đen thò đầu khỏi thùng giao hàng, vẽ nét mực. Màu lấy từ các biến trong styles.css. */
export function HeroCat() {
  return (
    <svg
      className="hero-cat"
      viewBox="30 0 580 440"
      fill="none"
      stroke="var(--art-ink)"
      strokeWidth="4"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d="M34 424H596" stroke="var(--art-rim)" strokeWidth="6"/>
      <path d="M470 300c60 6 92-32 78-84-8-30-42-32-48-8-5 20 18 28 24 12" stroke="var(--art-rim)" strokeWidth="32"/>
      <path d="M470 300c60 6 92-32 78-84-8-30-42-32-48-8-5 20 18 28 24 12" stroke="var(--art-ink)" strokeWidth="24"/>
      <path d="M150 286L88 236 206 214 258 262Z" fill="#E9B877" strokeWidth="6"/>
      <path d="M458 286l70-44-112-26-52 46Z" fill="#E9B877" strokeWidth="6"/>
      <path d="M196 300C188 236 196 176 206 142 200 108 206 76 216 54c3-7 10-8 15-3 20 18 38 36 50 54 20-5 42-5 62 0 12-18 30-36 50-54 5-5 12-4 15 3 10 22 16 54 10 88 10 34 18 94 10 158Z" fill="var(--art-ink)" stroke="var(--art-rim)" strokeWidth="6"/>
      <path d="M222 118c-1-18 3-34 7-44 11 10 21 21 29 32-14 3-26 7-36 12ZM402 118c1-18-3-34-7-44-11 10-21 21-29 32 14 3 26 7 36 12Z" fill="#FF9FAB" stroke="none"/>
      <path d="M226 172c18-26 56-24 74 14-20 24-60 22-74-14ZM398 172c-18-26-56-24-74 14 20 24 60 22 74-14Z" fill="var(--accent-bg)" stroke="#fff" strokeWidth="4"/>
      <path d="M264 156c10 14 10 30 0 46-10-16-10-32 0-46ZM360 156c10 14 10 30 0 46-10-16-10-32 0-46Z" fill="var(--art-ink)" stroke="none"/>
      <circle cx="256" cy="168" r="5" fill="#fff" stroke="none"/>
      <circle cx="352" cy="168" r="5" fill="#fff" stroke="none"/>
      <path d="M303 214h18l-9 10Z" fill="#FF9FAB" stroke="none"/>
      <path d="M312 226c-2 12-16 13-21 5M312 226c2 12 16 13 21 5" stroke="#fff" strokeWidth="4"/>
      <path d="M214 214l-46-10M214 228l-48 6M410 214l46-10M410 228l48 6" stroke="var(--text-primary)" strokeWidth="4"/>
      <path d="M150 286H458V424H150Z" fill="#F3CB90" strokeWidth="6"/>
      <path d="M276 286h56v44l-14-9-14 9-14-9-14 9Z" fill="var(--accent-bg)" strokeWidth="5"/>
      {DOTS.map(([x, y, r]) => (
        <circle key={`${x}-${y}`} cx={x} cy={y} r={r} fill="var(--art-ink)" stroke="none" />
      ))}
      <path d="M176 392h54M176 376h34" strokeWidth="5"/>
      <path d="M206 262c-22 0-28 18-26 40 1 12 14 16 26 16s25-4 26-16c2-22-4-40-26-40ZM402 262c-22 0-28 18-26 40 1 12 14 16 26 16s25-4 26-16c2-22-4-40-26-40Z" fill="var(--art-ink)" stroke="#fff" strokeWidth="4"/>
      <path d="M198 300v12M212 300v12M394 300v12M408 300v12" stroke="#fff" strokeWidth="4"/>
      <circle cx="90" cy="386" r="36" fill="var(--accent-bg)" strokeWidth="6"/>
      <path d="M60 368c20 4 42 20 50 46M70 356c22 4 44 22 54 42M58 394c10 2 22 10 28 24" />
      <path d="M118 410c14 12 24 14 34 13"/>
      <path d="M494 372v44c0 10 72 10 72 0v-44" fill="#5B8CFF" strokeWidth="6"/>
      <ellipse cx="530" cy="372" rx="36" ry="11" fill="#fff" strokeWidth="6"/>
      <path d="M508 398h44" stroke="#fff" strokeWidth="6"/>
      <path d="M118 96Q121.36 116.64 142 120Q121.36 123.36 118 144Q114.64 123.36 94 120Q114.64 116.64 118 96Z" fill="var(--accent-bg)" stroke="none"/>
      <path d="M168 59Q169.82 70.18 181 72Q169.82 73.82 168 85Q166.18 73.82 155 72Q166.18 70.18 168 59Z" fill="var(--text-primary)" stroke="none"/>
      <path d="M486 70Q489.08 88.92 508 92Q489.08 95.08 486 114Q482.92 95.08 464 92Q482.92 88.92 486 70Z" fill="var(--accent-bg)" stroke="none"/>
      <path d="M540 132Q541.68 142.32 552 144Q541.68 145.68 540 156Q538.32 145.68 528 144Q538.32 142.32 540 132Z" fill="var(--text-primary)" stroke="none"/>
      <path d="M74 179Q75.54 188.46 85 190Q75.54 191.54 74 201Q72.46 191.54 63 190Q72.46 188.46 74 179Z" fill="var(--text-primary)" stroke="none"/>
      <path d="M452 50l12-18M470 62l18-10M152 36l-8-20M128 58l-20-8" stroke="var(--text-primary)" strokeWidth="5"/>
    </svg>
  )
}
