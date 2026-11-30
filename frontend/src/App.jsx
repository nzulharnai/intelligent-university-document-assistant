import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { AuthProvider } from './context/AuthContext'
import { ToastProvider } from './context/ToastContext'
import { PublicOnlyRoute } from './components/RouteGuards'
import ProtectedRoute from './components/ProtectedRoute'
import ScrollButtons from './components/ScrollButtons'
import { ALL_ROLES, ROLE_ADMIN, ROLE_STUDENT, ROLE_TEACHER } from './constants/roles'
import AdminPage from './pages/AdminPage'
import AuditPage from './pages/AuditPage'
import AssignmentGradingPage from './pages/AssignmentGradingPage'
import AssistantPage from './pages/AssistantPage'
import TasksPage from './pages/TasksPage'
import AuthPage from './pages/AuthPage'
import CalendarPage from './pages/CalendarPage'
import CoursePage from './pages/CoursePage'
import JoinCoursePage from './pages/JoinCoursePage'
import NotificationsPage from './pages/NotificationsPage'
import CoursesPage from './pages/CoursesPage'
import Dashboard from './pages/Dashboard'
import DocumentPage from './pages/DocumentPage'
import DocumentVaultPage from './pages/DocumentVaultPage'
import SyllabiPage from './pages/SyllabiPage'
import OAuth2RedirectHandler from './pages/OAuth2RedirectHandler'

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <ToastProvider>
          <Routes>
            <Route element={<PublicOnlyRoute />}>
              <Route path="/login" element={<AuthPage />} />
            </Route>
            <Route path="/oauth2/redirect" element={<OAuth2RedirectHandler />} />
            <Route element={<ProtectedRoute allowedRoles={ALL_ROLES} />}>
              <Route path="/dashboard" element={<Dashboard />} />
              <Route path="/documents" element={<DocumentVaultPage />} />
              <Route path="/documents/:id" element={<DocumentPage />} />
              <Route path="/courses" element={<CoursesPage />} />
              <Route path="/courses/:id" element={<CoursePage />} />
              <Route path="/join/:code" element={<JoinCoursePage />} />
              <Route path="/notifications" element={<NotificationsPage />} />
              <Route path="/assistant" element={<AssistantPage />} />
            </Route>
            {/* Only a student has tasks of their own. */}
            <Route element={<ProtectedRoute allowedRoles={[ROLE_STUDENT]} />}>
              <Route path="/tasks" element={<TasksPage />} />
            </Route>
            <Route element={<ProtectedRoute allowedRoles={[ROLE_STUDENT, ROLE_TEACHER]} />}>
              <Route path="/calendar" element={<CalendarPage />} />
            </Route>
            <Route element={<ProtectedRoute allowedRoles={[ROLE_TEACHER, ROLE_ADMIN]} />}>
              <Route path="/courses/:courseId/assignments/:id" element={<AssignmentGradingPage />} />
            </Route>
            <Route element={<ProtectedRoute allowedRoles={[ROLE_ADMIN]} />}>
              <Route path="/admin" element={<AdminPage />} />
              <Route path="/admin/audit" element={<AuditPage />} />
              <Route path="/admin/syllabi" element={<SyllabiPage />} />
            </Route>
            <Route path="/" element={<Navigate to="/dashboard" replace />} />
            <Route path="*" element={<Navigate to="/dashboard" replace />} />
          </Routes>
          {/* "Наверх" / "Вниз" on every page that is longer than two screens. */}
          <ScrollButtons />
        </ToastProvider>
      </AuthProvider>
    </BrowserRouter>
  )
}
