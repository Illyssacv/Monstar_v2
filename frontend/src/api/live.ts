import { useEffect, useEffectEvent } from 'react'
import { logger } from '../lib/logger'
import { ApiError, openEvents } from './client'

/** Loại dữ liệu mà backend báo khi có thay đổi. */
export type Topic = 'orders' | 'products' | 'staff' | 'inbox' | 'services'

const listeners = new Set<{ topics: string[]; onChange: () => void }>()

function notify(topics?: string[]) {
  for (const l of listeners) if (!topics || l.topics.some((t) => topics.includes(t))) l.onChange()
}

/**
 * Giữ một kết nối nhận tin "dữ liệu vừa đổi" từ backend trong suốt phiên đăng nhập, mất thì tự nối lại.
 * Trả về hàm ngắt kết nối.
 */
export function connectLive() {
  const controller = new AbortController()
  const { signal } = controller

  async function run() {
    let missed = false // đã có lúc mất kết nối thì khi nối lại phải tải lại hết
    let delay = 1000
    while (!signal.aborted) {
      try {
        await openEvents((name, data) => {
          delay = 1000
          if (name === 'change') notify(data.split(','))
          else if (name === 'ready' && missed) notify()
        }, signal)
      } catch (err) {
        if (signal.aborted || (err instanceof ApiError && err.status === 401)) return
        logger.debug(`Mất kênh tự cập nhật, nối lại sau ${delay} ms`, err)
      }
      missed = true
      await new Promise((resolve) => setTimeout(resolve, delay))
      delay = Math.min(delay * 2, 30_000)
    }
  }
  run()
  return () => controller.abort()
}

/** Tải lại các nơi đang hiện loại dữ liệu này, chỉ trên máy này. */
export const refresh = (topic: Topic) => notify([topic])

/** Gọi `onChange` khi một trong các loại dữ liệu ('orders', 'products') vừa đổi ở bất kỳ máy nào. */
export function useLive(topics: Topic[], onChange: () => void) {
  const handler = useEffectEvent(onChange)
  const key = topics.join(',')
  useEffect(() => {
    if (!key) return
    const listener = { topics: key.split(','), onChange: () => handler() }
    listeners.add(listener)
    return () => {
      listeners.delete(listener)
    }
  }, [key])
}
