/** Mèo đen ló lên từ mép dưới banner. Màu lông và nền theo giao diện sáng / tối, xem styles.css. */
export function HeroCat() {
  return (
    <svg className="hero-cat" viewBox="0 0 620 330" preserveAspectRatio="xMaxYMax slice" aria-hidden="true">
      <radialGradient id="cat-back" cx="55%" cy="60%" r="45%">
        <stop offset="0" stopOpacity="0.75" style={{ stopColor: 'var(--hero-back)' }} />
        <stop offset="0.55" stopOpacity="0.28" style={{ stopColor: 'var(--hero-back)' }} />
        <stop offset="1" stopOpacity="0" style={{ stopColor: 'var(--hero-back)' }} />
      </radialGradient>
      <linearGradient id="cat-fur" x1="0" x2="0" y1="0" y2="1">
        <stop offset="0" style={{ stopColor: 'var(--fur-top)' }} />
        <stop offset="1" style={{ stopColor: 'var(--fur-bottom)' }} />
      </linearGradient>
      <linearGradient id="cat-rim" x1="0" x2="0" y1="0" y2="1">
        <stop offset="0" stopColor="#ffc56a" />
        <stop offset="0.65" stopColor="#f5a623" stopOpacity="0.14" />
        <stop offset="1" stopColor="#f5a623" stopOpacity="0" />
      </linearGradient>
      <radialGradient id="cat-iris" cx="50%" cy="55%" r="62%">
        <stop offset="0" stopColor="#ffe08a" />
        <stop offset="0.42" stopColor="#ffb733" />
        <stop offset="1" stopColor="#d97f06" />
      </radialGradient>
      <radialGradient id="cat-glow">
        <stop offset="0" stopColor="#f5a623" stopOpacity="0.42" />
        <stop offset="0.55" stopColor="#f5a623" stopOpacity="0.1" />
        <stop offset="1" stopColor="#f5a623" stopOpacity="0" />
      </radialGradient>
      <rect width="620" height="330" fill="url(#cat-back)" />
      <path
        d="M150 340C140 282 146 226 170 182C166 136 174 92 190 60C194 52 203 51 209 57C236 82 262 108 282 134C318 125 352 125 388 134C408 108 434 82 461 57C467 51 476 52 480 60C496 92 504 136 500 182C524 226 530 282 520 340Z"
        fill="url(#cat-fur)"
        stroke="url(#cat-rim)"
        strokeWidth="2"
        style={{ strokeOpacity: 'var(--rim)' }}
      />
      <path
        d="M194 168C190 134 194 106 203 84C224 104 243 124 258 143C234 148 212 156 194 168ZM476 168C480 134 476 106 467 84C446 104 427 124 412 143C436 148 458 156 476 168Z"
        fillOpacity="0.75"
        style={{ fill: 'var(--ear)' }}
      />
      <Eye x={262} />
      <Eye x={408} mirrored />
      <path d="M323 288C327 284 343 284 347 288C346 296 338 301 335 301C332 301 324 296 323 288Z" style={{ fill: 'var(--ear)' }} />
    </svg>
  )
}

function Eye({ x, mirrored }: { x: number; mirrored?: boolean }) {
  return (
    <>
      <ellipse cx={x} cy="236" rx="92" ry="66" fill="url(#cat-glow)" />
      <g transform={`translate(${x} 236) scale(${mirrored ? -1 : 1} 1)`}>
        <path d="M-50 -10C-32 -36 22 -34 50 11C22 33 -30 32 -50 -10Z" fill="url(#cat-iris)" />
        <path d="M-50 -10C-32 -36 22 -34 50 11C24 -20 -26 -24 -50 -10Z" fill="#5a3000" fillOpacity="0.35" />
        <path d="M0 -26C9 -12 9 13 0 27C-9 13 -9 -12 0 -26Z" fill="#0a0908" />
      </g>
      <ellipse cx={x - 13} cy="224" rx="5" ry="6.5" fill="#fff6e0" fillOpacity="0.9" />
    </>
  )
}
