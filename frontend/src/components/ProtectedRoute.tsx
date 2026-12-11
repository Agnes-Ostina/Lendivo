import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { useAuth } from '../context/useAuth'
import type { RoleCode } from '../types/auth'

interface ProtectedRouteProps {
  children: ReactNode
  allowedRoles?: readonly RoleCode[]
}

export function ProtectedRoute({ children, allowedRoles }: ProtectedRouteProps) {
  const { isAuthenticated, hasAnyRole } = useAuth()
  const location = useLocation()

  if (!isAuthenticated) {
    return (
      <Navigate
        to="/login"
        replace
        state={{
          from: `${location.pathname}${location.search}`,
        }}
      />
    )
  }

  if (allowedRoles && allowedRoles.length > 0 && !hasAnyRole(allowedRoles)) {
    return (
      <Navigate
        to="/forbidden"
        replace
        state={{
          attemptedPath: location.pathname,
          requiredRoles: allowedRoles,
        }}
      />
    )
  }

  return <>{children}</>
}
