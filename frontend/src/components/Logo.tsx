import { useId } from 'react'

/** Đôi mắt mèo hổ phách. Quầng sáng nằm sau nét mắt nên logo luôn sắc ở cỡ nhỏ. */
export function Logo({ width = 40 }: { width?: number }) {
  const glow = useId()
  const eye = (
    <>
      <path d="M-9 -1.5C-5.6 -6.2 3.6 -6 9 1.7C3.8 6 -5.2 5.6 -9 -1.5Z" fill="#f5a623" />
      <path d="M0 -4.9C1.8 -2.2 1.8 2.4 0 4.9C-1.8 2.4 -1.8 -2.2 0 -4.9Z" fill="#11100f" />
    </>
  )
  return (
    <svg width={width} height={width / 2} viewBox="0 0 48 24" aria-hidden="true">
      <radialGradient id={glow}>
        <stop offset="0" stopColor="#f5a623" stopOpacity="0.42" />
        <stop offset="1" stopColor="#f5a623" stopOpacity="0" />
      </radialGradient>
      <ellipse cx="13" cy="12" rx="13" ry="11" fill={`url(#${glow})`} />
      <ellipse cx="35" cy="12" rx="13" ry="11" fill={`url(#${glow})`} />
      <g transform="translate(13 12)">{eye}</g>
      <g transform="translate(35 12) scale(-1 1)">{eye}</g>
    </svg>
  )
}
