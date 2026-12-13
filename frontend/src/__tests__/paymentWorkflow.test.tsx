import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useNavigate } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import { AuthProvider } from '../context/AuthProvider'
import type { AuthResponse, RoleCode } from '../types/auth'
import type {
  InitiatePaymentResult,
  PaymentTransaction,
  ProviderPaymentSettings,
  ReservationPaymentSummary,
} from '../types/payment'
import type { ReservationDetail } from '../types/reservation'

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function buildLoginResponse(roles: RoleCode[]): AuthResponse {
  return {
    accessToken: 'in-memory-jwt-token',
    tokenType: 'Bearer',
    expiresInSeconds: 3600,
    user: {
      id: roles.includes('CUSTOMER') ? 'cust-1' : 'prov-1',
      fullName: roles.includes('CUSTOMER') ? 'Nimal Perera' : 'Studio Manager',
      email: roles.includes('CUSTOMER') ? 'nimal@lendivo.lk' : 'owner@lendivo.lk',
      phoneNumber: '+94771234567',
      accountStatus: 'ACTIVE',
      roles,
      createdAt: '2026-12-13T08:00:00Z',
      updatedAt: '2026-12-13T08:00:00Z',
    },
  }
}

function buildReservation(status: ReservationDetail['status'] = 'RESERVED'): ReservationDetail {
  return {
    id: 'res-pay-1',
    reservationReference: 'LND-20261213-PAY01',
    status,
    startDate: '2026-12-20',
    endDate: '2026-12-23',
    rentalDays: 3,
    totalRentalAmount: 6000,
    totalDepositAmount: 5000,
    grandTotalAmount: 11000,
    providerType: 'SHOP',
    providerDisplayName: 'Colombo Gear Hub',
    customerName: 'Nimal Perera',
    customerPhone: '+94771234567',
    notes: null,
    cancelledAt: null,
    cancellationReason: null,
    cancellable: status === 'RESERVED' || status === 'ADVANCE_PAID',
    nextOperationalStatus: status === 'RESERVED' ? 'ADVANCE_PAID' : 'RENTED',
    createdAt: '2026-12-13T08:00:00Z',
    updatedAt: '2026-12-13T08:00:00Z',
    items: [
      {
        id: 'ri-1',
        rentalItemId: 'item-1',
        itemName: 'Sony FX3 Cinema Rig',
        quantity: 1,
        unitRentalRate: 2000,
        rentalRateUnit: 'DAILY',
        depositPerUnit: 5000,
        lineRentalTotal: 6000,
        lineDepositTotal: 5000,
      },
    ],
    statusHistory: [
      {
        id: 'hist-1',
        previousStatus: null,
        newStatus: 'RESERVED',
        changedByName: 'Nimal Perera',
        changedAt: '2026-12-13T08:00:00Z',
        note: 'Reservation created.',
      },
    ],
  }
}

function buildTransaction(overrides: Partial<PaymentTransaction> = {}): PaymentTransaction {
  return {
    id: 'tx-1',
    reservationId: 'res-pay-1',
    reservationReference: 'LND-20261213-PAY01',
    reservationStatus: 'RESERVED',
    chargeBreakdownId: 'brk-1',
    settlementId: null,
    customerId: 'cust-1',
    customerName: 'Nimal Perera',
    providerProfileId: 'prof-1',
    providerDisplayName: 'Colombo Gear Hub',
    paymentMethod: 'PAYHERE_ONLINE',
    paymentPurpose: 'ADVANCE_PAYMENT',
    amount: 1800,
    currency: 'LKR',
    internalReference: 'PAY-20261213-ABCD1234',
    externalGatewayReference: null,
    status: 'PENDING',
    gatewayName: 'PAYHERE_SANDBOX',
    failureReason: null,
    succeededAt: null,
    createdAt: '2026-12-13T09:00:00Z',
    updatedAt: '2026-12-13T09:00:00Z',
    attempts: [
      {
        id: 'att-1',
        attemptNumber: 1,
        gatewayReference: null,
        attemptStatus: 'INITIATED',
        gatewayStatusCode: null,
        safeGatewayMessage: 'PayHere Sandbox checkout initiated.',
        initiatedAt: '2026-12-13T09:00:00Z',
        completedAt: null,
      },
    ],
    physicalConfirmation: null,
    callbacks: [],
    ...overrides,
  }
}

function buildSummary(overrides: Partial<ReservationPaymentSummary> = {}): ReservationPaymentSummary {
  return {
    reservationId: 'res-pay-1',
    reservationReference: 'LND-20261213-PAY01',
    reservationStatus: 'RESERVED',
    currency: 'LKR',
    onlinePaymentEnabled: true,
    payAtShopEnabled: false,
    rentalSubtotal: 6000,
    refundableDeposit: 5000,
    advanceAmountDue: 1800,
    advancePaid: false,
    remainingPickupAmount: 4200,
    remainingPickupPaid: false,
    additionalChargesAmount: 0,
    additionalChargesPaid: false,
    settlementStatus: null,
    finalAdditionalAmountDue: 0,
    finalSettlementPaid: false,
    finalRefundableAmount: 0,
    totalVerifiedPaid: 0,
    transactions: [],
    ...overrides,
  }
}

function TargetJumpButton({ to }: { to: string }) {
  const navigate = useNavigate()
  return (
    <button type="button" onClick={() => navigate(to)}>
      GoToTarget
    </button>
  )
}

function renderApp(initialEntries: string[], jumpTarget?: string) {
  return render(
    <MemoryRouter initialEntries={initialEntries}>
      <AuthProvider>
        <App />
        {jumpTarget && <TargetJumpButton to={jumpTarget} />}
      </AuthProvider>
    </MemoryRouter>,
  )
}

async function signIn(user: ReturnType<typeof userEvent.setup>) {
  await user.type(screen.getByLabelText(/Email address/i), 'user@lendivo.lk')
  await user.type(screen.getByLabelText(/^Password$/i), 'Password123!')
  await user.click(screen.getByRole('button', { name: /^Sign in$/i }))
}

describe('Payment workflow, PayHere Sandbox checkout, and pay-at-shop confirmation', () => {
  let fetchMock: ReturnType<typeof vi.fn>

  beforeEach(() => {
    fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    cleanup()
    vi.unstubAllGlobals()
  })

  it('enforces provider payment method restrictions, initiates PayHere Sandbox checkout with pending verification, and displays verified success and failure states', async () => {
    const user = userEvent.setup()
    const reservation = buildReservation('RESERVED')
    const initialSummary = buildSummary({ payAtShopEnabled: false })
    const pendingTx = buildTransaction({ status: 'PENDING' })
    const failedTx = buildTransaction({
      id: 'tx-fail',
      internalReference: 'PAY-20261213-FAIL99',
      status: 'FAILED',
      failureReason: 'Card declined in PayHere Sandbox.',
    })
    const initResult: InitiatePaymentResult = {
      transaction: pendingTx,
      payHereCheckout: {
        checkoutUrl: 'https://sandbox.payhere.lk/pay/checkout',
        sandbox: true,
        merchantId: '1229999',
        returnUrl: 'http://localhost:5173/payments/return?paymentId=tx-1&reservationId=res-pay-1',
        cancelUrl: 'http://localhost:5173/payments/cancel?paymentId=tx-1&reservationId=res-pay-1',
        notifyUrl: 'http://localhost:8080/api/payments/payhere/notify',
        orderId: pendingTx.internalReference,
        items: 'Lendivo Advance Payment - Sony FX3 Cinema Rig',
        currency: 'LKR',
        amount: '1800.00',
        firstName: 'Nimal',
        lastName: 'Perera',
        email: 'nimal@lendivo.lk',
        phone: '+94771234567',
        address: '45 Galle Road',
        city: 'Colombo',
        country: 'Sri Lanka',
        hash: 'SIGNEDHASH123',
        custom1: 'res-pay-1',
        custom2: 'ADVANCE_PAYMENT',
      },
    }
    const postInitSummary = buildSummary({ transactions: [pendingTx, failedTx] })
    const verifiedSummary = buildSummary({
      reservationStatus: 'ADVANCE_PAID',
      advancePaid: true,
      totalVerifiedPaid: 1800,
      finalAdditionalAmountDue: 1500,
      finalRefundableAmount: 0,
      transactions: [
        buildTransaction({
          status: 'SUCCEEDED',
          externalGatewayReference: 'PH-320099',
          succeededAt: '2026-12-13T09:05:00Z',
        }),
        failedTx,
      ],
    })

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['CUSTOMER']), 200))
      .mockResolvedValueOnce(jsonResponse(reservation, 200))
      .mockResolvedValueOnce(jsonResponse(initialSummary, 200))
      .mockResolvedValueOnce(jsonResponse(initResult, 201))
      .mockResolvedValueOnce(jsonResponse(reservation, 200))
      .mockResolvedValueOnce(jsonResponse(postInitSummary, 200))
      .mockResolvedValueOnce(jsonResponse(buildReservation('ADVANCE_PAID'), 200))
      .mockResolvedValueOnce(jsonResponse(verifiedSummary, 200))

    renderApp(['/login'], '/reservations/res-pay-1/payments')
    await signIn(user)
    await screen.findByRole('heading', { name: /Customer Dashboard/i })
    await user.click(screen.getByRole('button', { name: 'GoToTarget' }))

    // Verify provider restriction message (pay-at-shop disabled) and authoritative advance amount
    expect(
      await screen.findByText(/Pay-at-shop is disabled by this provider/i),
    ).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: /Pay at Shop/i })).not.toBeInTheDocument()

    // Initiate online PayHere Sandbox payment
    await user.click(screen.getByRole('button', { name: /Initiate PayHere Sandbox checkout/i }))

    expect(await screen.findByText(/Proceed to PayHere Sandbox/i)).toBeInTheDocument()
    expect(
      screen.getByRole('button', { name: /Continue to PayHere Sandbox \(LKR 1800\.00\)/i }),
    ).toBeInTheDocument()
    // Displays both Pending Verification and Failed transaction history states
    expect(screen.getByText('Pending Verification')).toBeInTheDocument()
    expect(screen.getByText('Failed')).toBeInTheDocument()
    expect(screen.getByText(/Card declined in PayHere Sandbox/i)).toBeInTheDocument()

    // Refresh payment status -> backend now returns verified SUCCEEDED & final settlement due
    await user.click(screen.getByRole('button', { name: /Refresh payment status/i }))
    expect(await screen.findByText('Succeeded')).toBeInTheDocument()
    expect(screen.getByText(/Gateway ref: PH-320099/i)).toBeInTheDocument()
    expect(screen.getByText('LKR 1,500.00')).toBeInTheDocument()
  })

  it('lets a Provider configure payment settings, blocks disabling both methods, and confirms pending pay-at-shop receipts with exact amount validation', async () => {
    const user = userEvent.setup()
    const initialSettings: ProviderPaymentSettings = {
      providerProfileId: 'prof-1',
      providerDisplayName: 'Colombo Gear Hub',
      onlinePaymentEnabled: true,
      payAtShopEnabled: false,
      updatedAt: '2026-12-13T08:00:00Z',
    }
    const updatedSettings: ProviderPaymentSettings = {
      ...initialSettings,
      payAtShopEnabled: true,
    }
    const pendingPhysical = buildTransaction({
      id: 'tx-shop-1',
      paymentMethod: 'PAY_AT_SHOP',
      gatewayName: 'PHYSICAL_SHOP',
      internalReference: 'PAY-20261213-SHOP01',
      amount: 1800,
      status: 'PENDING',
    })
    const confirmedPhysical = buildTransaction({
      ...pendingPhysical,
      status: 'SUCCEEDED',
      reservationStatus: 'ADVANCE_PAID',
      externalGatewayReference: 'RCP-2026-001',
      physicalConfirmation: {
        id: 'conf-1',
        transactionId: 'tx-shop-1',
        reservationId: 'res-pay-1',
        paymentPurpose: 'ADVANCE_PAYMENT',
        confirmedAmount: 1800,
        currency: 'LKR',
        confirmedByUserId: 'prov-1',
        confirmedByName: 'Studio Manager',
        receiptReference: 'RCP-2026-001',
        notes: 'Cash received',
        confirmedAt: '2026-12-13T10:00:00Z',
      },
    })

    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['SHOP_OWNER']), 200))
      .mockResolvedValueOnce(jsonResponse([pendingPhysical], 200))
      .mockResolvedValueOnce(jsonResponse(initialSettings, 200))
      .mockResolvedValueOnce(jsonResponse(updatedSettings, 200))
      .mockResolvedValueOnce(jsonResponse(confirmedPhysical, 200))
      .mockResolvedValueOnce(jsonResponse([confirmedPhysical], 200))
      .mockResolvedValueOnce(jsonResponse(updatedSettings, 200))

    renderApp(['/login'])
    await signIn(user)
    await screen.findByRole('heading', { name: /Shop Owner Dashboard/i })

    await user.click(screen.getByRole('link', { name: /^Payments$/i }))
    expect(
      await screen.findByRole('heading', { name: /Payment Methods & Transaction History/i }),
    ).toBeInTheDocument()

    // Disabling both payment methods triggers client-side validation error
    const onlineCheckbox = screen.getByLabelText(/Enable Online Payment/i)
    const shopCheckbox = screen.getByLabelText(/Enable Pay at Shop/i)
    await user.click(onlineCheckbox)
    await user.click(screen.getByRole('button', { name: /Save payment settings/i }))
    expect(
      await screen.findByText(/At least one payment method must remain enabled/i),
    ).toBeInTheDocument()

    // Re-enable online + enable pay-at-shop and save
    await user.click(onlineCheckbox)
    await user.click(shopCheckbox)
    await user.click(screen.getByRole('button', { name: /Save payment settings/i }))
    expect(
      await screen.findByText(/Provider payment method settings updated/i),
    ).toBeInTheDocument()

    // Attempt partial physical payment confirmation -> rejected client-side
    await user.click(screen.getByRole('button', { name: /Confirm physical payment/i }))
    const amountInput = screen.getByLabelText(/Confirmed amount/i)
    await user.clear(amountInput)
    await user.type(amountInput, '1000')
    await user.click(screen.getByRole('button', { name: /Confirm receipt/i }))
    expect(
      await screen.findByText(/Partial physical payments are not supported/i),
    ).toBeInTheDocument()

    // Confirm exact amount -> succeeds and updates table to Succeeded
    await user.clear(amountInput)
    await user.type(amountInput, '1800.00')
    await user.type(screen.getByLabelText(/Receipt reference/i), 'RCP-2026-001')
    await user.click(screen.getByRole('button', { name: /Confirm receipt/i }))

    await waitFor(() => {
      expect(screen.getByText(/Confirmed physical payment PAY-20261213-SHOP01/i)).toBeInTheDocument()
    })
    expect(screen.getByText('Succeeded', { selector: 'span.status-pill' })).toBeInTheDocument()
  })

  it('renders UX-only PayHere return page without faking success and handles API errors cleanly', async () => {
    renderApp(['/payments/return?paymentId=tx-1&reservationId=res-pay-1'])

    expect(
      await screen.findByRole('heading', { name: /Awaiting Backend Payment Verification/i }),
    ).toBeInTheDocument()
    expect(
      screen.getByText(/Returning from PayHere does not confirm a payment on its own/i),
    ).toBeInTheDocument()
    expect(screen.queryByText(/^Succeeded$/i)).not.toBeInTheDocument()
    cleanup()

    // Error state with retry on reservation payments load failure
    const user = userEvent.setup()
    fetchMock
      .mockResolvedValueOnce(jsonResponse(buildLoginResponse(['CUSTOMER']), 200))
      .mockResolvedValueOnce(
        jsonResponse({ code: 'PAYMENT_ACCESS_DENIED', message: 'Forbidden reservation access.' }, 403),
      )
      .mockResolvedValueOnce(
        jsonResponse({ code: 'PAYMENT_ACCESS_DENIED', message: 'Forbidden reservation access.' }, 403),
      )

    renderApp(['/login'], '/reservations/res-other/payments')
    await signIn(user)
    await screen.findByRole('heading', { name: /Customer Dashboard/i })
    await user.click(screen.getByRole('button', { name: 'GoToTarget' }))

    expect(await screen.findByText(/Forbidden reservation access/i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Retry/i })).toBeInTheDocument()
  })
})
