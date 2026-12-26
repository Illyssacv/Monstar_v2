import { useSyncExternalStore } from 'react'

export type Theme = 'light' | 'dark'

/** Trùng với đoạn script trong index.html, là nơi chọn giao diện trước khi trang được vẽ. */
const KEY = 'monstaring.theme'
const listeners = new Set<() => void>()

const current = (): Theme => (document.documentElement.dataset.theme === 'light' ? 'light' : 'dark')

function show(theme: Theme) {
  document.documentElement.dataset.theme = theme
  const page = getComputedStyle(document.documentElement).getPropertyValue('--bg-page').trim()
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', page)
  listeners.forEach((l) => l())
}

function saved() {
  try {
    return localStorage.getItem(KEY)
  } catch {
    return null
  }
}

function toggle() {
  const next = current() === 'light' ? 'dark' : 'light'
  try {
    localStorage.setItem(KEY, next)
  } catch {
    // Không lưu được thì lần sau lại theo cài đặt của máy
  }
  show(next)
}

const system = matchMedia('(prefers-color-scheme: light)')
system.addEventListener('change', () => {
  if (!saved()) show(system.matches ? 'light' : 'dark')
})
// Đổi ở tab khác thì tab này đổi theo
window.addEventListener('storage', (e) => {
  if (e.key === KEY) show(e.newValue === 'light' ? 'light' : 'dark')
})

function subscribe(listener: () => void) {
  listeners.add(listener)
  return () => {
    listeners.delete(listener)
  }
}

export function useTheme() {
  return { theme: useSyncExternalStore(subscribe, current), toggle }
}
