/** Thông báo của trình duyệt. Android chỉ cho gọi từ service worker nên coi như không hỗ trợ. */
export const canNotify = () => 'Notification' in window && window.isSecureContext && !/android/i.test(navigator.userAgent)

export const notifyPermission = (): NotificationPermission | 'unsupported' => (canNotify() ? Notification.permission : 'unsupported')

export function notify(title: string, body: string, path: string) {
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
