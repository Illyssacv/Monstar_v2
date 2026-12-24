/** localStorage có thể bị chặn hoặc chứa dữ liệu hỏng, khi đó web vẫn phải chạy. */
export function load(key, fallback) {
  try {
    return JSON.parse(localStorage.getItem(key)) ?? fallback
  } catch {
    return fallback
  }
}

export function save(key, value) {
  try {
    localStorage.setItem(key, JSON.stringify(value))
  } catch {
    // Không lưu được thì chỉ mất khi tải lại trang
  }
}
