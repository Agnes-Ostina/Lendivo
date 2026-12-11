import { createContext } from 'react'
import type {
  AuthResponse,
  LoginRequest,
  RegisterRequest,
  RoleAccessProbeResponse,
  RoleCode,
  UserProfile,
} from '../types/auth'

export interface AuthContextValue {
  user: UserProfile | null
  accessToken: string | null
  expiresAt: number | null
  isAuthenticated: boolean
  sessionNotice: string | null
  clearSessionNotice: () => void
  register: (request: RegisterRequest) => Promise<UserProfile>
  login: (request: LoginRequest) => Promise<AuthResponse>
  logout: (notice?: string) => void
  refreshCurrentUser: () => Promise<UserProfile | null>
  verifyRoleAccess: (role: RoleCode) => Promise<RoleAccessProbeResponse>
  hasRole: (role: RoleCode) => boolean
  hasAnyRole: (roles: readonly RoleCode[]) => boolean
}

export const AuthContext = createContext<AuthContextValue | null>(null)
