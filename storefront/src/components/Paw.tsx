export function Paw({ size = 24 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="5 5 22 21" fill="currentColor" aria-hidden="true">
      <ellipse cx="9" cy="14.5" rx="2.4" ry="3" />
      <ellipse cx="13.4" cy="9.6" rx="2.4" ry="3.1" />
      <ellipse cx="18.6" cy="9.6" rx="2.4" ry="3.1" />
      <ellipse cx="23" cy="14.5" rx="2.4" ry="3" />
      <path d="M16 14.8c-3.6 0-6.6 4-6.6 6.8 0 1.9 1.4 2.8 3 2.8 1.4 0 2.3-.7 3.6-.7s2.2.7 3.6.7c1.6 0 3-.9 3-2.8 0-2.8-3-6.8-6.6-6.8z" />
    </svg>
  )
}
