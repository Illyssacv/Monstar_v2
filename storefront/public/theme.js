// Chọn giao diện trước khi vẽ để không bị nháy: lựa chọn đã lưu, rồi tới cài đặt của máy (xem src/lib/theme.ts).
// Là file riêng vì CSP trong deploy/Caddyfile chặn mọi script viết thẳng trong trang.
{
  let theme
  try {
    theme = localStorage.getItem('monstaring.theme')
  } catch {
    // trình duyệt chặn lưu trữ thì theo cài đặt của máy
  }
  theme ||= matchMedia('(prefers-color-scheme: light)').matches ? 'light' : 'dark'
  document.documentElement.dataset.theme = theme
  if (theme === 'light') document.querySelector('meta[name="theme-color"]').content = '#ffffff'
}
