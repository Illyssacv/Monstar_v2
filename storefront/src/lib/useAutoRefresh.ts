import { useEffect, useEffectEvent } from 'react'

/**
 * Tự gọi `refresh` mỗi `seconds` giây, và ngay khi khách quay lại tab. Tab đang ẩn thì không gọi.
 * seconds = 0 là tắt. `whenHidden`: vẫn gọi khi tab đang ẩn, dùng để báo tin cho khách.
 */
export function useAutoRefresh(refresh: () => void, seconds: number, whenHidden = false) {
  const run = useEffectEvent(refresh)
  useEffect(() => {
    if (!seconds) return
    const tick = () => {
      if (whenHidden || document.visibilityState === 'visible') run()
    }
    const timer = setInterval(tick, seconds * 1000)
    document.addEventListener('visibilitychange', tick)
    return () => {
      clearInterval(timer)
      document.removeEventListener('visibilitychange', tick)
    }
  }, [seconds, whenHidden])
}
