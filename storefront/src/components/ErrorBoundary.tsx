import { Component, type ReactNode } from 'react'
import { logger } from '../lib/logger'

/** Giao diện lỗi lúc vẽ thì hiện trang báo lỗi thay vì trang trắng. */
export class ErrorBoundary extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false }

  static getDerivedStateFromError() {
    return { failed: true }
  }

  componentDidCatch(err: Error) {
    logger.panic('Giao diện không vẽ được', err)
  }

  render() {
    if (!this.state.failed) return this.props.children
    return (
      <main className="crash">
        <h1>Trang vừa gặp lỗi</h1>
        <p>Lỗi đã được ghi lại. Bạn tải lại trang để tiếp tục, giỏ hàng vẫn còn nguyên.</p>
        <button type="button" className="btn btn-main" onClick={() => location.reload()}>
          Tải lại trang
        </button>
      </main>
    )
  }
}
