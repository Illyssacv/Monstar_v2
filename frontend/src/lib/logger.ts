/**
 * Logger của web, cùng 5 tầng với backend (com.monstaring.log.Log):
 * debug – chi tiết để dò lỗi; info – việc bình thường; warn – bất thường nhưng web tự xử lý được;
 * error – một thao tác thất bại vì lỗi của web; panic – giao diện không dùng tiếp được.
 *
 * Khi chạy thật, console chỉ hiện từ warn. error và panic được gửi về backend để vào chung một chỗ xem.
 * Không ghi mật khẩu, token hay thông tin khách.
 */
type Level = 'debug' | 'info' | 'warn' | 'error' | 'panic'

const LEVELS: Level[] = ['debug', 'info', 'warn', 'error', 'panic']
const lowest: Level = import.meta.env.DEV ? 'debug' : 'warn'
const LOG_URL = (import.meta.env.VITE_API_BASE_URL || '/api').replace(/\/+$/, '') + '/shop/logs'

/** Trang lỗi lặp vô hạn cũng chỉ gửi tối đa từng này lần cho tới khi tải lại. */
const MAX_REPORTS = 10
const reported = new Set<string>()

function write(level: Level, message: string, err?: unknown) {
  if (LEVELS.indexOf(level) >= LEVELS.indexOf(lowest)) {
    const print = level === 'panic' ? console.error : console[level]
    print(`[${level.toUpperCase()}] ${message}`, ...(err === undefined ? [] : [err]))
  }
  if (level === 'error' || level === 'panic') report(level, message, err)
}

function report(level: Level, message: string, err: unknown) {
  const detail = err === undefined ? message : `${message}: ${err instanceof Error ? err.message : String(err)}`
  if (reported.has(detail) || reported.size >= MAX_REPORTS) return
  reported.add(detail)
  const stack = err instanceof Error ? err.stack : undefined
  fetch(LOG_URL, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ app: 'STAFF', level: level.toUpperCase(), message: detail, stack, page: location.pathname }),
    keepalive: true, // vẫn gửi xong khi người dùng đóng trang
  }).catch(() => undefined) // mất mạng thì chịu, ghi tiếp sẽ thành vòng lặp
}

export const logger = {
  debug: (message: string, err?: unknown) => write('debug', message, err),
  info: (message: string, err?: unknown) => write('info', message, err),
  warn: (message: string, err?: unknown) => write('warn', message, err),
  error: (message: string, err?: unknown) => write('error', message, err),
  panic: (message: string, err?: unknown) => write('panic', message, err),
}

/** Bắt các lỗi không ai xử lý. Gọi một lần lúc mở web. */
export function logUnhandledErrors() {
  window.addEventListener('error', (e) => {
    if (e.error) logger.error('Lỗi không ai xử lý', e.error) // không có e.error là lỗi của tiện ích trình duyệt
  })
  window.addEventListener('unhandledrejection', (e) => logger.error('Promise lỗi không ai xử lý', e.reason))
}
