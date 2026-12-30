import { logger } from './logger'

/** localStorage có thể bị chặn hoặc chứa dữ liệu hỏng, khi đó web vẫn phải chạy. */
export function load<T>(key: string, fallback: T): T {
  try {
    return (JSON.parse(localStorage.getItem(key) ?? 'null') as T | null) ?? fallback
  } catch (err) {
    logger.debug(`Không đọc được ${key} đã lưu`, err)
    return fallback
  }
}

export function save(key: string, value: unknown) {
  try {
    localStorage.setItem(key, JSON.stringify(value))
  } catch (err) {
    logger.debug(`Không lưu được ${key}`, err)
    // Không lưu được thì chỉ mất khi tải lại trang
  }
}
