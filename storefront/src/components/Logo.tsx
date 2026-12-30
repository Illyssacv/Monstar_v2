/** Đôi mắt mèo hổ phách trên nền đen, giống nhau ở cả hai giao diện sáng và tối. */
export function Logo() {
  return (
    <svg className="logo" width="46" height="36" viewBox="0 0 46 36" aria-hidden="true">
      <rect width="46" height="36" rx="10" fill="#14110d" />
      <g transform="translate(5 9) scale(0.75)">
        <path d="M3 10C8 3 18 4 23 14 17 20 7 19 3 10ZM45 10C40 3 30 4 25 14c6 6 16 5 20-4Z" fill="#f5a623" />
        <path d="M13 5.5c3 4 3 8 0 12-3-4-3-8 0-12ZM35 5.5c3 4 3 8 0 12-3-4-3-8 0-12Z" fill="#14110d" />
      </g>
    </svg>
  )
}
