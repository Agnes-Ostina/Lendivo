export type RoleCode =
  | 'CUSTOMER'
  | 'SHOP_OWNER'
  | 'INDIVIDUAL_LENDER'
  | 'RELOCATION_SELLER'
  | 'ADMIN'

export type PublicRoleCode = Exclude<RoleCode, 'ADMIN'>

export interface RoleMetadata {
  code: RoleCode
  label: string
  navLabel: string
  route: string
  accessProbeSegment: string
  summary: string
}

export const PUBLIC_REGISTRATION_ROLES: ReadonlyArray<{
  code: PublicRoleCode
  label: string
  description: string
}> = [
  {
    code: 'CUSTOMER',
    label: 'Customer',
    description: 'Discover, compare, and rent items from verified shops and lenders.',
  },
  {
    code: 'SHOP_OWNER',
    label: 'Shop Owner',
    description: 'Manage your rental store, inventory, bookings, and storefront operations.',
  },
  {
    code: 'INDIVIDUAL_LENDER',
    label: 'Individual Lender',
    description: 'List personal items for rent safely with structured verification and tracking.',
  },
  {
    code: 'RELOCATION_SELLER',
    label: 'Relocation Seller',
    description: 'Submit belongings when relocating and receive purchase offers from local shops.',
  },
]

export const ROLE_METADATA: Record<RoleCode, RoleMetadata> = {
  CUSTOMER: {
    code: 'CUSTOMER',
    label: 'Customer',
    navLabel: 'Customer',
    route: '/dashboard/customer',
    accessProbeSegment: 'customer',
    summary: 'Browse marketplace items, check date availability, and track your rental bookings.',
  },
  SHOP_OWNER: {
    code: 'SHOP_OWNER',
    label: 'Shop Owner',
    navLabel: 'Shop Owner',
    route: '/dashboard/shop-owner',
    accessProbeSegment: 'shop-owner',
    summary: 'Operate your rental shop, manage item inventory, and handle customer reservations.',
  },
  INDIVIDUAL_LENDER: {
    code: 'INDIVIDUAL_LENDER',
    label: 'Individual Lender',
    navLabel: 'Lender',
    route: '/dashboard/lender',
    accessProbeSegment: 'individual-lender',
    summary: 'Publish individual items for rent and monitor pickup and return schedules.',
  },
  RELOCATION_SELLER: {
    code: 'RELOCATION_SELLER',
    label: 'Relocation Seller',
    navLabel: 'Relocation',
    route: '/dashboard/relocation',
    accessProbeSegment: 'relocation-seller',
    summary: 'Submit relocation item bundles and review offers from participating Lendivo shops.',
  },
  ADMIN: {
    code: 'ADMIN',
    label: 'Administrator',
    navLabel: 'Admin',
    route: '/dashboard/admin',
    accessProbeSegment: 'admin',
    summary: 'Oversee platform accounts, shop approvals, lender verification, and dispute resolution.',
  },
}

const ROLE_LANDING_PRIORITY: readonly RoleCode[] = [
  'ADMIN',
  'SHOP_OWNER',
  'INDIVIDUAL_LENDER',
  'RELOCATION_SELLER',
  'CUSTOMER',
]

export function getDefaultRouteForRoles(roles: readonly RoleCode[]): string {
  for (const role of ROLE_LANDING_PRIORITY) {
    if (roles.includes(role)) {
      return ROLE_METADATA[role].route
    }
  }
  return ROLE_METADATA.CUSTOMER.route
}

export function getAllowedRoleRoutes(roles: readonly RoleCode[]): RoleMetadata[] {
  return ROLE_LANDING_PRIORITY.filter((role) => roles.includes(role)).map(
    (role) => ROLE_METADATA[role],
  )
}

export interface RegisterRequest {
  fullName: string
  email: string
  password: string
  phoneNumber?: string
  role?: PublicRoleCode
}

export interface LoginRequest {
  email: string
  password: string
}

export interface UserProfile {
  id: string
  fullName: string
  email: string
  phoneNumber: string | null
  accountStatus: string
  roles: RoleCode[]
  createdAt: string
  updatedAt: string
}

export interface AuthResponse {
  accessToken: string
  tokenType: string
  expiresInSeconds: number
  user: UserProfile
}

export interface RoleAccessProbeResponse {
  role: RoleCode
  authorized: boolean
}

export interface ApiErrorPayload {
  timestamp?: string
  status?: number
  error?: string
  code?: string
  message?: string
  path?: string
  fieldErrors?: Record<string, string>
}

export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly fieldErrors: Record<string, string>
  readonly isNetworkError: boolean

  constructor(options: {
    message: string
    status: number
    code: string
    fieldErrors?: Record<string, string>
    isNetworkError?: boolean
  }) {
    super(options.message)
    this.name = 'ApiError'
    this.status = options.status
    this.code = options.code
    this.fieldErrors = options.fieldErrors ?? {}
    this.isNetworkError = options.isNetworkError ?? false
  }
}
