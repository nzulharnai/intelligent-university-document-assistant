import { lazy, Suspense } from 'react'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { AuthProvider } from './context/AuthContext'
import { ToastProvider } from './context/ToastContext'
import { PublicOnlyRoute } from './components/RouteGuards'
import ProtectedRoute from './components/ProtectedRoute'
import ScrollButtons from './components/ScrollButtons'
import { ALL_ROLES, ROLE_ADMIN, ROLE_STUDENT, ROLE_TEACHER } from './constants/roles'
import AuthPage from './pages/AuthPage'
import OAuth2RedirectHandler from './pages/OAuth2RedirectHandler'
import FullScreenLoader from './components/FullScreenLoader'

// Pages other than the login page are loaded on demand: each becomes its own chunk, so the first load
// downloads only the login page and the shared code instead of the whole application.
const AdminPage = lazy(() => import('./pages/AdminPage'))
const AuditPage = lazy(() => import('./pages/AuditPage'))
const AssignmentGradingPage = lazy(() => import('./pages/AssignmentGradingPage'))
const AssistantPage = lazy(() => import('./pages/AssistantPage'))
const TasksPage = lazy(() => import('./pages/TasksPage'))
const CalendarPage = lazy(() => import('./pages/CalendarPage'))
const CoursePage = lazy(() => import('./pages/CoursePage'))
const JoinCoursePage = lazy(() => import('./pages/JoinCoursePage'))
const NotificationsPage = lazy(() => import('./pages/NotificationsPage'))
const CoursesPage = lazy(() => import('./pages/CoursesPage'))
const Dashboard = lazy(() => import('./pages/Dashboard'))
const DocumentPage = lazy(() => import('./pages/DocumentPage'))
const DocumentVaultPage = lazy(() => import('./pages/DocumentVaultPage'))
const SyllabiPage = lazy(() => import('./pages/SyllabiPage'))

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <ToastProvider>
          <Suspense fallback={<FullScreenLoader />}>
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
          </Suspense>
          {/* "Наверх" / "Вниз" on every page that is longer than two screens. */}
          <ScrollButtons />
        </ToastProvider>
      </AuthProvider>
    </BrowserRouter>
  )
}
