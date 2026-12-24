import { Navigate, Route, Routes } from 'react-router'
import { useAuth } from './auth/AuthContext'
import { homePath } from './auth/roles'
import { AppShell } from './components/AppShell'
import ChangePasswordPage from './pages/ChangePasswordPage'
import LoginPage from './pages/LoginPage'
import { SCREENS } from './screens'

export default function App() {
  const { user, can } = useAuth()

  if (!user) {
    return (
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="*" element={<Navigate to="/login" replace />} />
      </Routes>
    )
  }

  if (user.mustChangePassword) return <ChangePasswordPage />

  // Màn hình không đủ quyền không có route nên tự về màn hình mặc định của vai trò
  return (
    <Routes>
      <Route element={<AppShell />}>
        {SCREENS.filter((s) => can(s.role)).map(({ path, page: Page }) => (
          <Route key={path} path={path} element={<Page />} />
        ))}
      </Route>
      <Route path="*" element={<Navigate to={homePath(user.role)} replace />} />
    </Routes>
  )
}
