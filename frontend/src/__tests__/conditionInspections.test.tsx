import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useNavigate } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import { AuthProvider } from '../context/AuthProvider'
import type { AuthResponse, RoleCode } from '../types/auth'
import type { ConditionInspection, InspectionEvidence } from '../types/inspection'
import type { ReservationDetail } from '../types/reservation'

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function buildLoginResponse(roles: RoleCode[]): AuthResponse {
  return {
    accessToken: 'eyJ.inspection.jwt.token',
    tokenType: 'Bearer',
    expiresInSeconds: 3600,
    user: {
      id: '77777777-7777-7777-7777-777777777777',
      fullName: roles.includes('CUSTOMER') ? 'Amaya Fernando' : 'Shop Inspector',
      email: 'user@example.com',
      phoneNumber: '+94771234567',
      accountStatus: 'ACTIVE',
      roles,
      createdAt: '2026-12-12T10:00:00Z',
      updatedAt: '2026-12-12T10:00:00Z',
    },
  }
}

function buildReservation(status: ReservationDetail['status'] = 'RENTED'): ReservationDetail {
  return {
    id: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
    reservationReference: 'LND-20261212-INSP0001',
    status,
    nextOperationalStatus: status === 'RENTED' ? 'RETURNED' : 'QUALITY_TEST',
    cancellable: false,
    startDate: '2027-01-10',
    endDate: '2027-01-13',
    rentalDays: 3,
    totalRentalAmount: 27000,
    totalDepositAmount: 25000,
    grandTotalAmount: 52000,
    notes: null,
    providerType: 'SHOP',
    providerDisplayName: 'Colombo Lens Rentals',
    customerName: 'Amaya Fernando',
    customerPhone: '+94771234567',
    cancelledAt: null,
    cancellationReason: null,
    items: [
      {
        id: 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
        rentalItemId: '11111111-1111-1111-1111-111111111111',
        itemName: 'Sony FX3 Cinema Camera',
        quantity: 1,
        unitRentalRate: 9000,
        rentalRateUnit: 'DAILY',
        depositPerUnit: 25000,
        lineRentalTotal: 27000,
        lineDepositTotal: 25000,
      },
    ],
    statusHistory: [],
    createdAt: '2026-12-12T10:00:00Z',
    updatedAt: '2026-12-12T10:00:00Z',
  }
}

function buildEvidence(overrides: Partial<InspectionEvidence> = {}): InspectionEvidence {
  return {
    id: 'eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee',
    inspectionId: 'cccccccc-cccc-cccc-cccc-cccccccccccc',
    originalFilename: 'pickup-front.png',
    contentType: 'image/png',
    fileSize: 32000,
    caption: 'Front body check',
    uploadedByName: 'Shop Inspector',
    accessUrl: 'https://silo.local.test/presigned/inspections/pickup-front.png',
    uploadedAt: '2026-12-12T10:20:00Z',
    ...overrides,
  }
}

function buildInspection(overrides: Partial<ConditionInspection> = {}): ConditionInspection {
  return {
    id: 'cccccccc-cccc-cccc-cccc-cccccccccccc',
    reservationId: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
    reservationReference: 'LND-20261212-INSP0001',
    reservationItemId: 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
    rentalItemId: '11111111-1111-1111-1111-111111111111',
    itemName: 'Sony FX3 Cinema Camera',
    inspectionType: 'PICKUP',
    status: 'NOT_STARTED',
    observedCondition: null,
    conditionNotes: null,
    missingAccessories: null,
    remarks: null,
    initiatedByName: 'Shop Inspector',
    completedByName: null,
    completedAt: null,
    baselineCondition: {
      preExistingDamage: 'Minor scratch near tripod mount.',
      wearAndTear: 'Light grip wear.',
      missingAccessories: 'No neck strap.',
      specialNotes: 'Keep sensor capped.',
      photos: [
        {
          id: 'base-1',
          originalFilename: 'catalog-front.png',
          accessUrl: 'https://silo.local.test/presigned/catalog-front.png',
        },
      ],
    },
    evidence: [],
    customerAcknowledgement: null,
    providerAcknowledgement: null,
    createdAt: '2026-12-12T10:15:00Z',
    updatedAt: '2026-12-12T10:15:00Z',
    ...overrides,
  }
}

function NavHelper({ target }: { target: string }) {
  const navigate = useNavigate()
  return (
    <button type="button" onClick={() => navigate(target)}>
      GoToTarget
    </button>
  )
}

function renderApp(initialEntries: string[], navTarget?: string) {
  return render(
    <MemoryRouter initialEntries={initialEntries}>
      <AuthProvider>
        <App />
        {navTarget && <NavHelper target={navTarget} />}
      </AuthProvider>
    </MemoryRouter>,
  )
}

async function signIn(user: ReturnType<typeof userEvent.setup>) {
  await user.type(screen.getByLabelText(/Email address/i), 'user@example.com')
  await user.type(screen.getByLabelText(/^Password$/i), 'StrongPass123!')
  await user.click(screen.getByRole('button', { name: /^Sign in$/i }))
}

describe('Pickup and return condition inspections with photo evidence', () => {
  const fetchMock = vi.fn<typeof fetch>()

  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('lets a Provider start pickup inspection, view original baseline, upload evidence, complete, and acknowledge separately from return inspection', async () => {
    const user = userEvent.setup()
    const reservation = buildReservation('RENTED')
    const createdPickup = buildInspection()
    const updatedPickup = buildInspection({
      status: 'IN_PROGRESS',
      observedCondition: 'Good working order at handover.',
      conditionNotes: 'Batteries 100% charged.',
      updatedAt: '2026-12-12T10:18:00Z',
    })
    const uploadedEvidence = buildEvidence()
    const completedPickup = buildInspection({
      status: 'COMPLETED',
      observedCondition: 'Good working order at handover.',
      conditionNotes: 'Batteries 100% charged.',
      completedByName: 'Shop Inspector',
      completedAt: '2026-12-12T10:25:00Z',
      evidence: [uploadedEvidence],
      updatedAt: '2026-12-12T10:25:00Z',
    })
    const ackedPickup = buildInspection({
      ...completedPickup,
      providerAcknowledgement: {
        id: 'ack-p-1',
        party: 'PROVIDER',
        acknowledgedByName: 'Shop Inspector',
        note: 'Handover verified',
        acknowledgedAt: '2026-12-12T10:26:00Z',
      },
      updatedAt: '2026-12-12T10:26:00Z',
    })

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['SHOP_OWNER']), 200))
      .mockResolvedValueOnce(jsonResponse(reservation, 200))
      .mockResolvedValueOnce(jsonResponse([], 200))
      .mockResolvedValueOnce(jsonResponse(createdPickup, 201))
      .mockResolvedValueOnce(jsonResponse(updatedPickup, 200))
      .mockResolvedValueOnce(jsonResponse([uploadedEvidence], 201))
      .mockResolvedValueOnce(jsonResponse(completedPickup, 200))
      .mockResolvedValueOnce(jsonResponse(ackedPickup, 200))

    renderApp(['/login'], `/reservations/${reservation.id}/inspections`)
    await signIn(user)
    await screen.findByRole('heading', { name: /Shop Owner Dashboard/i })

    await user.click(screen.getByRole('button', { name: 'GoToTarget' }))
    expect(
      await screen.findByRole('heading', { name: /Condition Inspections · LND-20261212-INSP0001/i }),
    ).toBeInTheDocument()

    // Start pickup inspection
    await user.click(screen.getByRole('button', { name: /Start pickup inspection/i }))
    expect(await screen.findByText(/Pickup inspection started\./i)).toBeInTheDocument()

    // Original catalogue baseline condition & photo displayed read-only
    expect(screen.getByText(/Original catalogue condition/i)).toBeInTheDocument()
    expect(screen.getByText('Minor scratch near tripod mount.')).toBeInTheDocument()
    expect(screen.getByAltText('catalog-front.png')).toBeInTheDocument()

    // Save pickup condition details
    await user.type(screen.getByLabelText(/Observed condition/i), 'Good working order at handover.')
    await user.type(screen.getByLabelText(/Condition notes/i), 'Batteries 100% charged.')
    await user.click(screen.getByRole('button', { name: /Save pickup notes/i }))
    expect(await screen.findByText(/Inspection condition notes saved\./i)).toBeInTheDocument()

    // Rejects invalid file type client-side before hitting API
    const uploadInput = document.getElementById('pickup-evidence-upload') as HTMLInputElement
    const invalidFile = new File(['bad'], 'report.pdf', { type: 'application/pdf' })
    fireEvent.change(uploadInput, { target: { files: [invalidFile] } })
    expect(await screen.findByText(/"report\.pdf" is not a supported format/i)).toBeInTheDocument()

    // Upload valid PNG photo and show preview
    const validPng = new File([new Uint8Array([0x89, 0x50, 0x4e, 0x47])], 'pickup-front.png', {
      type: 'image/png',
    })
    fireEvent.change(uploadInput, { target: { files: [validPng] } })
    expect(await screen.findByText(/Uploaded 1 evidence photo\./i)).toBeInTheDocument()
    const preview = screen.getByAltText('Front body check') as HTMLImageElement
    expect(preview.src).toBe(uploadedEvidence.accessUrl)

    // Complete pickup inspection via confirmation dialog
    await user.click(screen.getByRole('button', { name: /^Complete pickup inspection$/i }))
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    const completeBtns = screen.getAllByRole('button', { name: /^Complete pickup inspection$/i })
    await user.click(completeBtns[completeBtns.length - 1])
    expect(
      await screen.findByText(/Pickup inspection marked as Completed\./i),
    ).toBeInTheDocument()

    // Record provider acknowledgement while return inspection remains separate and Not Started
    await user.click(screen.getByRole('button', { name: /Acknowledge pickup \(Provider\)/i }))
    expect(await screen.findByText(/Provider acknowledgement recorded\./i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Start return inspection/i })).toBeInTheDocument()
  })

  it('lets a Customer view pickup & return inspections separately and record customer acknowledgement', async () => {
    const user = userEvent.setup()
    const reservation = buildReservation('RETURNED')
    const completedPickup = buildInspection({
      status: 'COMPLETED',
      observedCondition: 'Clean at pickup',
      completedByName: 'Shop Inspector',
      completedAt: '2026-12-12T10:25:00Z',
      evidence: [buildEvidence()],
    })
    const completedReturn = buildInspection({
      id: 'dddddddd-dddd-dddd-dddd-dddddddddddd',
      inspectionType: 'RETURN',
      status: 'COMPLETED',
      observedCondition: 'Clean at return',
      completedByName: 'Shop Inspector',
      completedAt: '2026-12-12T15:00:00Z',
      evidence: [
        buildEvidence({
          id: 'ev-ret-1',
          inspectionId: 'dddddddd-dddd-dddd-dddd-dddddddddddd',
          originalFilename: 'return-body.png',
          caption: 'Return check photo',
          accessUrl: 'https://silo.local.test/presigned/inspections/return-body.png',
        }),
      ],
    })
    const ackedPickup = {
      ...completedPickup,
      customerAcknowledgement: {
        id: 'ack-c-1',
        party: 'CUSTOMER' as const,
        acknowledgedByName: 'Amaya Fernando',
        note: 'Agreed',
        acknowledgedAt: '2026-12-12T10:30:00Z',
      },
    }

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['CUSTOMER']), 200))
      .mockResolvedValueOnce(jsonResponse(reservation, 200))
      .mockResolvedValueOnce(jsonResponse([completedPickup, completedReturn], 200))
      .mockResolvedValueOnce(jsonResponse(ackedPickup, 200))

    renderApp(['/login'], `/reservations/${reservation.id}/inspections`)
    await signIn(user)
    await screen.findByRole('heading', { name: /Customer Dashboard/i })

    await user.click(screen.getByRole('button', { name: 'GoToTarget' }))
    expect(await screen.findByText('Clean at pickup')).toBeInTheDocument()
    expect(screen.getByText('Clean at return')).toBeInTheDocument()
    expect(screen.getByAltText('Front body check')).toBeInTheDocument()
    expect(screen.getByAltText('Return check photo')).toBeInTheDocument()

    // Customer submits customer acknowledgement on pickup
    await user.click(screen.getByRole('button', { name: /Acknowledge pickup \(Customer\)/i }))
    await waitFor(() => {
      expect(screen.getByText(/Customer acknowledgement recorded\./i)).toBeInTheDocument()
    })
  })

  it('redirects unauthenticated users to login and displays 403 error state for unauthorized reservation access', async () => {
    renderApp(['/reservations/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa/inspections'])
    expect(await screen.findByRole('heading', { name: /Sign in to Lendivo/i })).toBeInTheDocument()
    cleanup()

    const user = userEvent.setup()
    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['CUSTOMER']), 200))
      .mockResolvedValueOnce(
        jsonResponse(
          {
            status: 403,
            code: 'RESERVATION_ACCESS_DENIED',
            message: 'You do not have permission to view this reservation.',
          },
          403,
        ),
      )
      .mockResolvedValueOnce(
        jsonResponse(
          {
            status: 403,
            code: 'INSPECTION_ACCESS_DENIED',
            message: 'You do not have permission to access inspections for this reservation.',
          },
          403,
        ),
      )

    renderApp(['/login'], '/reservations/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa/inspections')
    await signIn(user)
    await screen.findByRole('heading', { name: /Customer Dashboard/i })
    await user.click(screen.getByRole('button', { name: 'GoToTarget' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/do not have permission/i)
  })
})
