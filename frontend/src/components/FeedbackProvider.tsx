import { useMemo, useRef, useState, type ReactNode } from 'react'
import { CircleAlert, CircleCheck, X } from 'lucide-react'
import { Dialog } from './Dialog'
import { FeedbackContext, type Question } from './FeedbackContext'

const DURATION = { success: 4000, error: 8000 }

interface Toast {
  id: number
  tone: keyof typeof DURATION
  text: string
}

export function FeedbackProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<Toast[]>([])
  const [question, setQuestion] = useState<(Question & { resolve: (ok: boolean) => void }) | null>(null)
  const nextId = useRef(0)

  const dismiss = (id: number) => setToasts((list) => list.filter((t) => t.id !== id))

  const value = useMemo(() => {
    const push = (tone: Toast['tone'], text: string) => {
      const id = nextId.current++
      setToasts((list) => [...list.slice(-2), { id, tone, text }])
      setTimeout(() => dismiss(id), DURATION[tone])
    }
    return {
      success: (text: string) => push('success', text),
      error: (text: string) => push('error', text),
      confirm: (options: Question) => new Promise<boolean>((resolve) => setQuestion({ ...options, resolve })),
    }
  }, [])

  function answer(ok: boolean) {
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
