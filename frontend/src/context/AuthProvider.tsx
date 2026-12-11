import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { authApi } from '../services/authApi'
import {
  ApiError,
  type AuthResponse,
  type LoginRequest,
  type RegisterRequest,
  type RoleAccessProbeResponse,
  type RoleCode,
  type UserProfile,
} from '../types/auth'
import { AuthContext, type AuthContextValue } from './authContextValue'

interface SessionState {
  accessToken: string
  expiresAt: number
  user: UserProfile
}

export function AuthProvider({ children }: { children: ReactNode }) {
  // Strictly in-memory authentication state: never persisted to localStorage or sessionStorage.
  // Refreshing the browser clears this state and requires signing in again.
  const [session, setSession] = useState<SessionState | null>(null)
  const [sessionNotice, setSessionNotice] = useState<string | null>(null)
  const expiryTimerRef = useRef<number | null>(null)

  const clearExpiryTimer = useCallback(() => {
    if (expiryTimerRef.current !== null) {
      window.clearTimeout(expiryTimerRef.current)
      expiryTimerRef.current = null
    }
  }, [])

  const clearSession = useCallback(
    (notice?: string) => {
      clearExpiryTimer()
      setSession(null)
      setSessionNotice(notice ?? null)
    },
    [clearExpiryTimer],
  )

  useEffect(() => {
    clearExpiryTimer()
    if (!session) {
      return
    }

    const remainingMs = session.expiresAt - Date.now()
    if (remainingMs <= 0) {
      expiryTimerRef.current = window.setTimeout(() => {
        clearSession('Your session has expired. Please sign in again.')
      }, 0)
      return
    }

    expiryTimerRef.current = window.setTimeout(() => {
      clearSession('Your session has expired. Please sign in again.')
    }, remainingMs)

    return clearExpiryTimer
  }, [session, clearExpiryTimer, clearSession])

  const getActiveToken = useCallback((): string | null => {
    if (!session) {
      return null
    }
    if (Date.now() >= session.expiresAt) {
      clearSession('Your session has expired. Please sign in again.')
      return null
    }
    return session.accessToken
  }, [session, clearSession])

  const register = useCallback(async (request: RegisterRequest): Promise<UserProfile> => {
    return authApi.register(request)
  }, [])

  const login = useCallback(
    async (request: LoginRequest): Promise<AuthResponse> => {
      const response = await authApi.login(request)
      const expiresInMs = Math.max(response.expiresInSeconds, 0) * 1000
      if (expiresInMs <= 0) {
        clearSession('Your session has expired. Please sign in again.')
        throw new ApiError({
          message: 'The received session token is already expired. Please try signing in again.',
          status: 401,
          code: 'TOKEN_EXPIRED',
        })
      }
      setSessionNotice(null)
      setSession({
        accessToken: response.accessToken,
        expiresAt: Date.now() + expiresInMs,
        user: response.user,
      })
      return response
    },
    [clearSession],
  )

  const logout = useCallback(
    (notice?: string) => {
      clearSession(notice ?? 'You have been signed out.')
    },
    [clearSession],
  )

  const refreshCurrentUser = useCallback(async (): Promise<UserProfile | null> => {
    const token = getActiveToken()
    if (!token) {
      return null
    }
    try {
      const profile = await authApi.getCurrentUser(token)
      setSession((current) => (current ? { ...current, user: profile } : null))
      return profile
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        clearSession(error.message)
        return null
      }
      throw error
    }
  }, [getActiveToken, clearSession])

  const verifyRoleAccess = useCallback(
    async (role: RoleCode): Promise<RoleAccessProbeResponse> => {
      const token = getActiveToken()
      if (!token) {
        throw new ApiError({
          message: 'Your session has expired. Please sign in again.',
          status: 401,
          code: 'TOKEN_EXPIRED',
        })
      }
      try {
        return await authApi.verifyRoleAccess(role, token)
      } catch (error) {
        // 401 means authentication expired/invalid -> clear session.
        // 403 means authenticated but forbidden -> keep session active!
        if (error instanceof ApiError && error.status === 401) {
          clearSession(error.message)
        }
        throw error
      }
    },
    [getActiveToken, clearSession],
  )

  const clearSessionNotice = useCallback(() => {
    setSessionNotice(null)
  }, [])

  const isAuthenticated = session !== null && Date.now() < session.expiresAt

  const hasRole = useCallback(
    (role: RoleCode): boolean => {
      if (!isAuthenticated || !session) {
        return false
      }
      return session.user.roles.includes(role)
    },
    [isAuthenticated, session],
  )

  const hasAnyRole = useCallback(
    (roles: readonly RoleCode[]): boolean => {
      if (!isAuthenticated || !session) {
        return false
      }
      return roles.some((role) => session.user.roles.includes(role))
    },
    [isAuthenticated, session],
  )

  const value = useMemo<AuthContextValue>(
    () => ({
      user: isAuthenticated && session ? session.user : null,
      accessToken: isAuthenticated && session ? session.accessToken : null,
      expiresAt: isAuthenticated && session ? session.expiresAt : null,
      isAuthenticated,
      sessionNotice,
      clearSessionNotice,
      register,
      login,
      logout,
      refreshCurrentUser,
      verifyRoleAccess,
      hasRole,
      hasAnyRole,
    }),
    [
      isAuthenticated,
      session,
      sessionNotice,
      clearSessionNotice,
      register,
      login,
      logout,
      refreshCurrentUser,
      verifyRoleAccess,
      hasRole,
      hasAnyRole,
    ],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
