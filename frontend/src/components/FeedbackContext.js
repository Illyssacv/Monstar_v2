import { createContext, useContext } from 'react'

export const FeedbackContext = createContext(null)

/** { success(text), error(text), confirm({ title, message, action }) => Promise<boolean> } */
export const useFeedback = () => useContext(FeedbackContext)
