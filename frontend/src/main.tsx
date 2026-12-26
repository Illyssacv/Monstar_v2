import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router'
import '@fontsource-variable/plus-jakarta-sans/wght.css'
import './styles.css'
import App from './App'
import { AuthProvider } from './auth/AuthProvider'
import { FeedbackProvider } from './components/FeedbackProvider'

const root = document.getElementById('root')
if (!root) throw new Error('Thiếu #root trong index.html')

createRoot(root).render(
  <StrictMode>
    <BrowserRouter>
      <AuthProvider>
        <FeedbackProvider>
          <App />
        </FeedbackProvider>
      </AuthProvider>
    </BrowserRouter>
  </StrictMode>,
)
