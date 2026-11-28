import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { useAuth } from '../../context/AuthContext'

interface Props {
  roles?: string[]
}

export function ProtectedRoute({ roles }: Props) {
  const { user, loading, hasRole } = useAuth()
  const location = useLocation()

  if (loading) {
    return <div className="min-h-screen flex items-center justify-center text-sm text-[var(--firme-muted)]">Cargando sesión...</div>
  }
  if (!user) {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />
  }
  if (roles && roles.length > 0 && !hasRole(...roles)) {
    return <div className="min-h-screen flex items-center justify-center text-sm text-red-600">No tiene permisos para acceder a esta sección.</div>
  }
  return <Outlet />
}
