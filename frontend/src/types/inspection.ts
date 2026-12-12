import { ALLOWED_IMAGE_MIME_TYPES, MAX_IMAGE_SIZE_BYTES } from './catalogue'

export type InspectionType = 'PICKUP' | 'RETURN'

export type InspectionStatus = 'NOT_STARTED' | 'IN_PROGRESS' | 'COMPLETED'

export type AcknowledgementParty = 'CUSTOMER' | 'PROVIDER'

export interface BaselinePhoto {
  id: string
  originalFilename: string
  accessUrl: string
}

export interface BaselineConditionSnapshot {
  preExistingDamage: string | null
  wearAndTear: string | null
  missingAccessories: string | null
  specialNotes: string | null
  photos: BaselinePhoto[]
}

export interface InspectionEvidence {
  id: string
  inspectionId: string
  originalFilename: string
  contentType: string
  fileSize: number
  caption: string | null
  uploadedByName: string
  accessUrl: string
  uploadedAt: string
}

export interface InspectionAcknowledgement {
  id: string
  party: AcknowledgementParty
  acknowledgedByName: string
  note: string | null
  acknowledgedAt: string
}

export interface ConditionInspection {
  id: string
  reservationId: string
  reservationReference: string
  reservationItemId: string
  rentalItemId: string
  itemName: string
  inspectionType: InspectionType
  status: InspectionStatus
  observedCondition: string | null
  conditionNotes: string | null
  missingAccessories: string | null
  remarks: string | null
  initiatedByName: string
  completedByName: string | null
  completedAt: string | null
  baselineCondition: BaselineConditionSnapshot
  evidence: InspectionEvidence[]
  customerAcknowledgement: InspectionAcknowledgement | null
  providerAcknowledgement: InspectionAcknowledgement | null
  createdAt: string
  updatedAt: string
}

export interface CreateInspectionInput {
  rentalItemId: string
  observedCondition?: string
  conditionNotes?: string
  missingAccessories?: string
  remarks?: string
}

export interface UpdateInspectionInput {
  observedCondition?: string
  conditionNotes?: string
  missingAccessories?: string
  remarks?: string
}

export const MAX_EVIDENCE_PER_INSPECTION = 10

export const INSPECTION_STATUS_LABELS: Record<InspectionStatus, string> = {
  NOT_STARTED: 'Not Started',
  IN_PROGRESS: 'In Progress',
  COMPLETED: 'Completed',
}

export function inspectionStatusPillClass(status: InspectionStatus): string {
  switch (status) {
    case 'COMPLETED':
      return 'status-pill status-pill-approved'
    case 'IN_PROGRESS':
      return 'status-pill status-pill-pending'
    case 'NOT_STARTED':
      return 'status-pill status-pill-rejected'
  }
}

export function validateInspectionEvidenceFiles(files: File[], existingCount = 0): string | null {
  if (files.length === 0) {
    return 'Select at least one photo to upload.'
  }
  if (existingCount + files.length > MAX_EVIDENCE_PER_INSPECTION) {
    return `You can upload at most ${MAX_EVIDENCE_PER_INSPECTION} photos per inspection.`
  }
  for (const file of files) {
    if (!ALLOWED_IMAGE_MIME_TYPES.includes(file.type as (typeof ALLOWED_IMAGE_MIME_TYPES)[number])) {
      return `"${file.name}" is not a supported format. Use JPEG, PNG, or WebP images.`
    }
    if (file.size === 0) {
      return `"${file.name}" is empty.`
    }
    if (file.size > MAX_IMAGE_SIZE_BYTES) {
      return `"${file.name}" exceeds the 5 MB photo size limit.`
    }
  }
  return null
}
