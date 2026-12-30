import { createContext, useContext } from 'react'

export interface Question {
  title: string
  message: string
  /** Chữ trên nút đồng ý. */
  action: string
  tone?: 'danger' | 'primary'
}

interface Feedback {
  success: (text: string) => void
  error: (text: string) => void
  info: (text: string) => void
  confirm: (question: Question) => Promise<boolean>
}

export const FeedbackContext = createContext<Feedback | null>(null)

export function useFeedback() {
  const feedback = useContext(FeedbackContext)
  if (!feedback) throw new Error('useFeedback phải nằm trong FeedbackProvider')
  return feedback
}
