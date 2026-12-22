import { useMemo, useRef, useState } from 'react'
import { CircleAlert, CircleCheck, X } from 'lucide-react'
import { Dialog } from './Dialog'
import { FeedbackContext } from './FeedbackContext'

const DURATION = { success: 4000, error: 8000 }

export function FeedbackProvider({ children }) {
  const [toasts, setToasts] = useState([])
  const [question, setQuestion] = useState(null)
  const nextId = useRef(0)

  const dismiss = (id) => setToasts((list) => list.filter((t) => t.id !== id))

  const value = useMemo(() => {
    const push = (tone, text) => {
      const id = nextId.current++
      setToasts((list) => [...list.slice(-2), { id, tone, text }])
      setTimeout(() => dismiss(id), DURATION[tone])
    }
    return {
      success: (text) => push('success', text),
      error: (text) => push('error', text),
      confirm: (options) => new Promise((resolve) => setQuestion({ ...options, resolve })),
    }
  }, [])

  function answer(ok) {
    question?.resolve(ok)
    setQuestion(null)
  }

  return (
    <FeedbackContext value={value}>
      {children}

      <div className="toasts" role="status" aria-live="polite">
        {toasts.map((t) => (
          <div key={t.id} className={`toast toast-${t.tone}`}>
            {t.tone === 'error' ? <CircleAlert size={18} /> : <CircleCheck size={18} />}
            <span>{t.text}</span>
            <button type="button" className="icon-btn" aria-label="Đóng thông báo" onClick={() => dismiss(t.id)}>
              <X size={16} />
            </button>
          </div>
        ))}
      </div>

      {question && (
        <Dialog title={question.title} size="small" onClose={() => answer(false)}>
          <div className="dialog-body">{question.message}</div>
          <div className="dialog-foot">
            <button type="button" className="btn btn-ghost" data-autofocus onClick={() => answer(false)}>
              Không
            </button>
            <button type="button" className={`btn btn-${question.tone ?? 'danger'}`} onClick={() => answer(true)}>
              {question.action}
            </button>
          </div>
        </Dialog>
      )}
    </FeedbackContext>
  )
}
