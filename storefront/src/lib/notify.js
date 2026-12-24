/** Thông báo của trình duyệt. Android chỉ cho gọi từ service worker nên coi như không hỗ trợ. */
export const canNotify = () => 'Notification' in window && window.isSecureContext && !/android/i.test(navigator.userAgent)

export const notifyPermission = () => (canNotify() ? Notification.permission : 'unsupported')

export function notify(title, body, path) {
  if (notifyPermission() !== 'granted') return
  try {
    const n = new Notification(title, { body, tag: path }) // cùng tag: mở nhiều tab vẫn chỉ hiện một thông báo
    n.onclick = () => {
      window.focus()
      n.close()
    }
  } catch {
    // Trình duyệt không cho tạo: khách vẫn thấy thông báo trong trang
  }
}
