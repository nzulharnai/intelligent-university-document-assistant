import { Link, Navigate, Outlet, useLocation } from 'react-router-dom'
import { ShieldX } from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import { normalizeRole } from '../constants/roles'
import FullScreenLoader from './FullScreenLoader'
import Navbar from './Navbar'
import PageContainer from './ui/PageContainer'
import PageMessage from './ui/PageMessage'
import { buttonClass } from './ui/styles'

// Without allowedRoles any logged-in user passes; otherwise the user's role must be in the list.
// Both sides are normalized, so "STUDENT" and "ROLE_STUDENT" are treated as the same role.
export default function ProtectedRoute({ allowedRoles }) {
  const { isAuthenticated, loading, role } = useAuth()
  const location = useLocation()

  if (loading) return <FullScreenLoader />
  if (!isAuthenticated) return <Navigate to="/login" replace state={{ from: location }} />
  if (allowedRoles && !allowedRoles.some((allowed) => normalizeRole(allowed) === normalizeRole(role))) {
    return <AccessDenied />
  }
  return <Outlet />
}

function AccessDenied() {
  return (
    <div className="min-h-screen bg-page">
      <Navbar />
      <PageContainer width="narrow" spacing="compact">
        <PageMessage
          icon={ShieldX}
          tone="danger"
          eyebrow="Ошибка 403"
          title="Доступ запрещён"
          description="У вашей роли нет прав для просмотра этой страницы. Если это ошибка, обратитесь в деканат."
          actions={<Link to="/dashboard" className={buttonClass()}>Вернуться в личный кабинет</Link>}
        />
      </PageContainer>
    </div>
  )
}
