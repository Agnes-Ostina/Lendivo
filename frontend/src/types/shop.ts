export type ShopStatus = 'ACTIVE' | 'INACTIVE'

export interface Shop {
  id: string
  providerProfileId: string
  ownerUserId: string
  name: string
  description: string | null
  contactPhone: string
  contactEmail: string | null
  rentalTerms: string | null
  status: ShopStatus
  createdAt: string
  updatedAt: string
}

export interface ShopLocation {
  id: string
  shopId: string
  locationName: string
  addressLine: string
  city: string
  district: string
  latitude: number | null
  longitude: number | null
  contactPhone: string | null
  operatingHours: string
  primaryLocation: boolean
  status: ShopStatus
  createdAt: string
  updatedAt: string
}

export interface ShopFormValues {
  name: string
  description: string
  contactPhone: string
  contactEmail: string
  rentalTerms: string
}

export interface ShopLocationFormValues {
  locationName: string
  addressLine: string
  city: string
  district: string
  latitude: string
  longitude: string
  contactPhone: string
  operatingHours: string
  primaryLocation: boolean
}

export interface SaveShopRequest {
  name: string
  description?: string
  contactPhone: string
  contactEmail?: string
  rentalTerms?: string
}

export interface SaveShopLocationRequest {
  locationName: string
  addressLine: string
  city: string
  district: string
  latitude?: number
  longitude?: number
  contactPhone?: string
  operatingHours: string
  primaryLocation?: boolean
}
