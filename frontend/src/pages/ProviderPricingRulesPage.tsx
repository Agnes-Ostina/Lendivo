import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../context/useAuth'
import { pricingApi } from '../services/pricingApi'
import { shopApi } from '../services/shopApi'
import { ApiError } from '../types/auth'
import { formatCurrency, RENTAL_RATE_UNIT_LABELS, type RentalRateUnit } from '../types/catalogue'
import {
  ADVANCE_PAYMENT_TYPE_LABELS,
  LATE_FEE_UNIT_LABELS,
  type AdvancePaymentType,
  type LateFeeUnit,
  type ProviderPricingRule,
} from '../types/pricing'
import type { Shop } from '../types/shop'

const RATE_UNITS: RentalRateUnit[] = ['HOURLY', 'DAILY', 'WEEKLY']
const ADVANCE_TYPES: AdvancePaymentType[] = ['PERCENTAGE', 'FIXED_AMOUNT']
const LATE_UNITS: LateFeeUnit[] = ['HOURLY', 'DAILY']

export function ProviderPricingRulesPage() {
  const { accessToken, user, logout } = useAuth()
  const navigate = useNavigate()

  const isShopOwner = user?.roles.includes('SHOP_OWNER') ?? false
  const isAdminOnly =
    (user?.roles.includes('ADMIN') ?? false) &&
    !isShopOwner &&
    !(user?.roles.includes('INDIVIDUAL_LENDER') ?? false)

  const [rules, setRules] = useState<ProviderPricingRule[]>([])
  const [shops, setShops] = useState<Shop[]>([])
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [editingRuleId, setEditingRuleId] = useState<string | null>(null)
  const [showForm, setShowForm] = useState(false)

  // Form fields
  const [shopId, setShopId] = useState('')
  const [ruleName, setRuleName] = useState('')
  const [rentalRate, setRentalRate] = useState('')
  const [rentalRateUnit, setRentalRateUnit] = useState<RentalRateUnit>('DAILY')
  const [minRentalDuration, setMinRentalDuration] = useState('1')
  const [advancePaymentType, setAdvancePaymentType] = useState<AdvancePaymentType>('PERCENTAGE')
  const [advancePaymentValue, setAdvancePaymentValue] = useState('25')
  const [refundableDeposit, setRefundableDeposit] = useState('0')
  const [lateFeeAmount, setLateFeeAmount] = useState('0')
  const [lateFeeUnit, setLateFeeUnit] = useState<LateFeeUnit>('DAILY')
  const [additionalChargeDescription, setAdditionalChargeDescription] = useState('')
  const [additionalChargeAmount, setAdditionalChargeAmount] = useState('0')
  const [effectiveFrom, setEffectiveFrom] = useState('')
  const [effectiveTo, setEffectiveTo] = useState('')

  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [feedback, setFeedback] = useState<{
    kind: 'success' | 'error' | 'info'
    message: string
  } | null>(null)

  const handleApiError = useCallback(
    (err: unknown, fallback: string) => {
      if (err instanceof ApiError) {
        if (err.status === 401) {
          logout('Your session has expired. Please sign in again.')
          navigate('/login', { replace: true })
          return
        }
        setFieldErrors(err.fieldErrors)
        setFeedback({ kind: 'error', message: err.message })
        return
      }
      setFeedback({ kind: 'error', message: fallback })
    },
    [logout, navigate],
  )

  const loadData = useCallback(async () => {
    if (!accessToken) return
    setLoading(true)
    try {
      const [fetchedRules, fetchedShops] = await Promise.all([
        pricingApi.listPricingRules(accessToken),
        isShopOwner ? shopApi.listShops(accessToken) : Promise.resolve([] as Shop[]),
      ])
      setRules(fetchedRules)
      setShops(fetchedShops.filter((s) => s.status === 'ACTIVE'))
    } catch (err) {
      handleApiError(err, 'Unable to load provider pricing rules.')
    } finally {
      setLoading(false)
    }
  }, [accessToken, handleApiError, isShopOwner])

  useEffect(() => {
    void loadData()
  }, [loadData])

  const resetForm = () => {
    setEditingRuleId(null)
    setShopId('')
    setRuleName('')
    setRentalRate('')
    setRentalRateUnit('DAILY')
    setMinRentalDuration('1')
    setAdvancePaymentType('PERCENTAGE')
    setAdvancePaymentValue('25')
    setRefundableDeposit('0')
    setLateFeeAmount('0')
    setLateFeeUnit('DAILY')
    setAdditionalChargeDescription('')
    setAdditionalChargeAmount('0')
    setEffectiveFrom('')
    setEffectiveTo('')
    setFieldErrors({})
  }

  const startEdit = (rule: ProviderPricingRule) => {
    setEditingRuleId(rule.id)
    setShopId(rule.shopId ?? '')
    setRuleName(rule.ruleName)
    setRentalRate(String(rule.rentalRate))
    setRentalRateUnit(rule.rentalRateUnit)
    setMinRentalDuration(String(rule.minRentalDuration))
    setAdvancePaymentType(rule.advancePaymentType)
    setAdvancePaymentValue(String(rule.advancePaymentValue))
    setRefundableDeposit(String(rule.refundableDeposit))
    setLateFeeAmount(String(rule.lateFeeAmount))
    setLateFeeUnit(rule.lateFeeUnit)
    setAdditionalChargeDescription(rule.additionalChargeDescription ?? '')
    setAdditionalChargeAmount(String(rule.additionalChargeAmount))
    setEffectiveFrom(rule.effectiveFrom ?? '')
    setEffectiveTo(rule.effectiveTo ?? '')
    setFieldErrors({})
    setShowForm(true)
  }

  const validateForm = (): Record<string, string> => {
    const errors: Record<string, string> = {}
    if (!ruleName.trim()) errors.ruleName = 'Rule name is required.'
    const rateNum = Number(rentalRate)
    if (rentalRate.trim() === '' || Number.isNaN(rateNum) || rateNum <= 0) {
      errors.rentalRate = 'Rental rate must be greater than zero.'
    }
    const minDur = Number(minRentalDuration)
    if (!Number.isInteger(minDur) || minDur < 1) {
      errors.minRentalDuration = 'Minimum rental duration must be at least 1.'
    }
    const advNum = Number(advancePaymentValue)
    if (advancePaymentValue.trim() === '' || Number.isNaN(advNum) || advNum < 0) {
      errors.advancePaymentValue = 'Advance payment value cannot be negative.'
    } else if (advancePaymentType === 'PERCENTAGE' && advNum > 100) {
      errors.advancePaymentValue = 'Advance payment percentage must be between 0 and 100.'
    }
    const depNum = Number(refundableDeposit)
    if (refundableDeposit.trim() === '' || Number.isNaN(depNum) || depNum < 0) {
      errors.refundableDeposit = 'Refundable deposit cannot be negative.'
    }
    const lateNum = Number(lateFeeAmount)
    if (lateFeeAmount.trim() === '' || Number.isNaN(lateNum) || lateNum < 0) {
      errors.lateFeeAmount = 'Late fee amount cannot be negative.'
    }
    const addNum = Number(additionalChargeAmount)
    if (additionalChargeAmount.trim() === '' || Number.isNaN(addNum) || addNum < 0) {
      errors.additionalChargeAmount = 'Additional charge cannot be negative.'
    } else if (addNum > 0 && !additionalChargeDescription.trim()) {
      errors.additionalChargeDescription =
        'Provide a description when an additional charge amount is set.'
    }
    if (effectiveFrom && effectiveTo && effectiveTo < effectiveFrom) {
      errors.effectiveTo = 'Effective end date must be on or after the start date.'
    }
    return errors
  }

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!accessToken || saving) return

    const errors = validateForm()
    setFieldErrors(errors)
    if (Object.keys(errors).length > 0) return

    setSaving(true)
    setFeedback(null)
    try {
      const payload = {
        shopId: shopId || undefined,
        ruleName: ruleName.trim(),
        rentalRate: Number(rentalRate),
        rentalRateUnit,
        minRentalDuration: Number(minRentalDuration),
        advancePaymentType,
        advancePaymentValue: Number(advancePaymentValue),
        refundableDeposit: Number(refundableDeposit),
        lateFeeAmount: Number(lateFeeAmount),
        lateFeeUnit,
        additionalChargeDescription: additionalChargeDescription.trim() || undefined,
        additionalChargeAmount: Number(additionalChargeAmount),
        effectiveFrom: effectiveFrom || undefined,
        effectiveTo: effectiveTo || undefined,
      }

      if (editingRuleId) {
        const updated = await pricingApi.updatePricingRule(accessToken, editingRuleId, payload)
        setRules((prev) => prev.map((r) => (r.id === updated.id ? updated : r)))
        setFeedback({ kind: 'success', message: `Pricing rule "${updated.ruleName}" updated.` })
      } else {
        const created = await pricingApi.createPricingRule(accessToken, payload)
        setRules((prev) => [created, ...prev])
        setFeedback({ kind: 'success', message: `Pricing rule "${created.ruleName}" created.` })
      }

      resetForm()
      setShowForm(false)
    } catch (err) {
      handleApiError(err, 'Unable to save pricing rule.')
    } finally {
      setSaving(false)
    }
  }

  const handleToggleActive = async (rule: ProviderPricingRule) => {
    if (!accessToken || saving) return
    setSaving(true)
    setFeedback(null)
    try {
      const updated = await pricingApi.togglePricingRuleStatus(accessToken, rule.id, !rule.active)
      setRules((prev) => prev.map((r) => (r.id === updated.id ? updated : r)))
      setFeedback({
        kind: 'info',
        message: `Pricing rule "${updated.ruleName}" is now ${updated.active ? 'Active' : 'Inactive'}.`,
      })
    } catch (err) {
      handleApiError(err, 'Unable to change pricing rule status.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <section
      className="dashboard-card shop-management-card"
      aria-labelledby="pricing-rules-heading"
    >
      <div className="profile-header-row">
        <div>
          <p className="eyebrow">PROVIDER PRICING CONFIGURATION</p>
          <h1 id="pricing-rules-heading" className="dashboard-title">
            Provider Pricing Rules
          </h1>
          <p className="dashboard-summary">
            Configure rental rate defaults, advance payment rules, refundable deposits, late fee
            rates, and additional charges. Existing reservation snapshots are never altered by later
            rule updates.
          </p>
        </div>

        {!isAdminOnly && !showForm && (
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => {
              resetForm()
              setShowForm(true)
              setFeedback(null)
            }}
          >
            New pricing rule
          </button>
        )}
      </div>

      {feedback && (
        <div
          className={`alert alert-${feedback.kind}`}
          role={feedback.kind === 'error' ? 'alert' : 'status'}
        >
          {feedback.message}
        </div>
      )}

      {showForm && !isAdminOnly && (
        <div className="account-panel shop-form-panel">
          <h2 className="panel-title">
            {editingRuleId ? 'Edit pricing rule' : 'Create pricing rule'}
          </h2>
          <form className="auth-form" onSubmit={handleSubmit} noValidate>
            <div className="form-grid">
              <div className="field-group">
                <label className="field-label" htmlFor="rule-name">
                  Rule name
                </label>
                <input
                  id="rule-name"
                  type="text"
                  className={`field-input${fieldErrors.ruleName ? ' field-input-error' : ''}`}
                  value={ruleName}
                  onChange={(e) => setRuleName(e.target.value)}
                  placeholder="e.g. Standard Camera Rental Terms"
                  disabled={saving}
                />
                {fieldErrors.ruleName && <p className="field-error">{fieldErrors.ruleName}</p>}
              </div>

              {isShopOwner && (
                <div className="field-group">
                  <label className="field-label" htmlFor="rule-shop">
                    Applies to shop <span className="field-optional">(optional)</span>
                  </label>
                  <select
                    id="rule-shop"
                    className="field-input"
                    value={shopId}
                    onChange={(e) => setShopId(e.target.value)}
                    disabled={saving}
                  >
                    <option value="">Default for all my listings</option>
                    {shops.map((shop) => (
                      <option key={shop.id} value={shop.id}>
                        {shop.name}
                      </option>
                    ))}
                  </select>
                </div>
              )}
            </div>

            <div className="form-grid-three">
              <div className="field-group">
                <label className="field-label" htmlFor="rule-rate">
                  Default rental rate (LKR)
                </label>
                <input
                  id="rule-rate"
                  type="number"
                  min="0.01"
                  step="0.01"
                  className={`field-input${fieldErrors.rentalRate ? ' field-input-error' : ''}`}
                  value={rentalRate}
                  onChange={(e) => setRentalRate(e.target.value)}
                  disabled={saving}
                />
                {fieldErrors.rentalRate && <p className="field-error">{fieldErrors.rentalRate}</p>}
              </div>

              <div className="field-group">
                <label className="field-label" htmlFor="rule-unit">
                  Rate unit
                </label>
                <select
                  id="rule-unit"
                  className="field-input"
                  value={rentalRateUnit}
                  onChange={(e) => setRentalRateUnit(e.target.value as RentalRateUnit)}
                  disabled={saving}
                >
                  {RATE_UNITS.map((unit) => (
                    <option key={unit} value={unit}>
                      {RENTAL_RATE_UNIT_LABELS[unit]}
                    </option>
                  ))}
                </select>
              </div>

              <div className="field-group">
                <label className="field-label" htmlFor="rule-min-duration">
                  Minimum duration
                </label>
                <input
                  id="rule-min-duration"
                  type="number"
                  min="1"
                  step="1"
                  className={`field-input${fieldErrors.minRentalDuration ? ' field-input-error' : ''}`}
                  value={minRentalDuration}
                  onChange={(e) => setMinRentalDuration(e.target.value)}
                  disabled={saving}
                />
                {fieldErrors.minRentalDuration && (
                  <p className="field-error">{fieldErrors.minRentalDuration}</p>
                )}
              </div>
            </div>

            <div className="form-grid-three">
              <div className="field-group">
                <label className="field-label" htmlFor="rule-advance-type">
                  Advance payment type
                </label>
                <select
                  id="rule-advance-type"
                  className="field-input"
                  value={advancePaymentType}
                  onChange={(e) => setAdvancePaymentType(e.target.value as AdvancePaymentType)}
                  disabled={saving}
                >
                  {ADVANCE_TYPES.map((t) => (
                    <option key={t} value={t}>
                      {ADVANCE_PAYMENT_TYPE_LABELS[t]}
                    </option>
                  ))}
                </select>
              </div>

              <div className="field-group">
                <label className="field-label" htmlFor="rule-advance-value">
                  Advance payment value
                </label>
                <input
                  id="rule-advance-value"
                  type="number"
                  min="0"
                  step="0.01"
                  className={`field-input${fieldErrors.advancePaymentValue ? ' field-input-error' : ''}`}
                  value={advancePaymentValue}
                  onChange={(e) => setAdvancePaymentValue(e.target.value)}
                  disabled={saving}
                />
                {fieldErrors.advancePaymentValue && (
                  <p className="field-error">{fieldErrors.advancePaymentValue}</p>
                )}
              </div>

              <div className="field-group">
                <label className="field-label" htmlFor="rule-deposit">
                  Default deposit (LKR)
                </label>
                <input
                  id="rule-deposit"
                  type="number"
                  min="0"
                  step="0.01"
                  className={`field-input${fieldErrors.refundableDeposit ? ' field-input-error' : ''}`}
                  value={refundableDeposit}
                  onChange={(e) => setRefundableDeposit(e.target.value)}
                  disabled={saving}
                />
                {fieldErrors.refundableDeposit && (
                  <p className="field-error">{fieldErrors.refundableDeposit}</p>
                )}
              </div>
            </div>

            <div className="form-grid">
              <div className="field-group">
                <label className="field-label" htmlFor="rule-late-fee">
                  Late fee amount (LKR)
                </label>
                <input
                  id="rule-late-fee"
                  type="number"
                  min="0"
                  step="0.01"
                  className={`field-input${fieldErrors.lateFeeAmount ? ' field-input-error' : ''}`}
                  value={lateFeeAmount}
                  onChange={(e) => setLateFeeAmount(e.target.value)}
                  disabled={saving}
                />
                {fieldErrors.lateFeeAmount && (
                  <p className="field-error">{fieldErrors.lateFeeAmount}</p>
                )}
              </div>

              <div className="field-group">
                <label className="field-label" htmlFor="rule-late-unit">
                  Late fee unit
                </label>
                <select
                  id="rule-late-unit"
                  className="field-input"
                  value={lateFeeUnit}
                  onChange={(e) => setLateFeeUnit(e.target.value as LateFeeUnit)}
                  disabled={saving}
                >
                  {LATE_UNITS.map((u) => (
                    <option key={u} value={u}>
                      {LATE_FEE_UNIT_LABELS[u]}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            <div className="form-grid">
              <div className="field-group">
                <label className="field-label" htmlFor="rule-additional-desc">
                  Additional charge description <span className="field-optional">(optional)</span>
                </label>
                <input
                  id="rule-additional-desc"
                  type="text"
                  className={`field-input${fieldErrors.additionalChargeDescription ? ' field-input-error' : ''}`}
                  value={additionalChargeDescription}
                  onChange={(e) => setAdditionalChargeDescription(e.target.value)}
                  placeholder="e.g. Cleaning & calibration fee"
                  disabled={saving}
                />
                {fieldErrors.additionalChargeDescription && (
                  <p className="field-error">{fieldErrors.additionalChargeDescription}</p>
                )}
              </div>

              <div className="field-group">
                <label className="field-label" htmlFor="rule-additional-amount">
                  Additional charge amount (LKR)
                </label>
                <input
                  id="rule-additional-amount"
                  type="number"
                  min="0"
                  step="0.01"
                  className={`field-input${fieldErrors.additionalChargeAmount ? ' field-input-error' : ''}`}
                  value={additionalChargeAmount}
                  onChange={(e) => setAdditionalChargeAmount(e.target.value)}
                  disabled={saving}
                />
                {fieldErrors.additionalChargeAmount && (
                  <p className="field-error">{fieldErrors.additionalChargeAmount}</p>
                )}
              </div>
            </div>

            <div className="form-grid">
              <div className="field-group">
                <label className="field-label" htmlFor="rule-eff-from">
                  Effective from <span className="field-optional">(optional)</span>
                </label>
                <input
                  id="rule-eff-from"
                  type="date"
                  className="field-input"
                  value={effectiveFrom}
                  onChange={(e) => setEffectiveFrom(e.target.value)}
                  disabled={saving}
                />
              </div>

              <div className="field-group">
                <label className="field-label" htmlFor="rule-eff-to">
                  Effective to <span className="field-optional">(optional)</span>
                </label>
                <input
                  id="rule-eff-to"
                  type="date"
                  className={`field-input${fieldErrors.effectiveTo ? ' field-input-error' : ''}`}
                  value={effectiveTo}
                  onChange={(e) => setEffectiveTo(e.target.value)}
                  disabled={saving}
                />
                {fieldErrors.effectiveTo && (
                  <p className="field-error">{fieldErrors.effectiveTo}</p>
                )}
              </div>
            </div>

            <div className="panel-actions">
              <button type="submit" className="btn btn-primary" disabled={saving}>
                {saving ? 'Saving...' : editingRuleId ? 'Save rule changes' : 'Create pricing rule'}
              </button>
              <button
                type="button"
                className="btn btn-secondary"
                onClick={() => {
                  resetForm()
                  setShowForm(false)
                }}
                disabled={saving}
              >
                Cancel
              </button>
            </div>
          </form>
        </div>
      )}

      {loading ? (
        <p className="field-hint" role="status">
          Loading pricing rules...
        </p>
      ) : rules.length === 0 ? (
        <div className="empty-state-panel">
          <h2>No pricing rules configured yet</h2>
          <p>
            Add a pricing rule to configure advance payment percentages, late return fee rates, and
            optional additional charges.
          </p>
        </div>
      ) : (
        <div className="location-cards">
          {rules.map((rule) => (
            <article key={rule.id} className="location-card">
              <div className="location-card-head">
                <div className="shop-detail-title-row">
                  <h2 className="location-card-title">{rule.ruleName}</h2>
                  <span
                    className={
                      rule.active
                        ? 'status-pill status-pill-approved'
                        : 'status-pill status-pill-rejected'
                    }
                  >
                    {rule.active ? 'Active' : 'Inactive'}
                  </span>
                  {rule.shopName && <span className="role-badge">{rule.shopName}</span>}
                </div>

                <div className="shop-detail-actions">
                  {!isAdminOnly && (
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => startEdit(rule)}
                      disabled={saving}
                    >
                      Edit
                    </button>
                  )}
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={() => void handleToggleActive(rule)}
                    disabled={saving}
                  >
                    {rule.active ? 'Deactivate' : 'Activate'}
                  </button>
                </div>
              </div>

              <dl className="account-details shop-details-grid">
                <div>
                  <dt>Rate / unit</dt>
                  <dd>
                    {formatCurrency(rule.rentalRate)} ({RENTAL_RATE_UNIT_LABELS[rule.rentalRateUnit]}
                    , min {rule.minRentalDuration})
                  </dd>
                </div>
                <div>
                  <dt>Advance payment</dt>
                  <dd>
                    {rule.advancePaymentType === 'PERCENTAGE'
                      ? `${rule.advancePaymentValue}% of rental`
                      : formatCurrency(rule.advancePaymentValue)}
                  </dd>
                </div>
                <div>
                  <dt>Late return fee</dt>
                  <dd>
                    {formatCurrency(rule.lateFeeAmount)} ({LATE_FEE_UNIT_LABELS[rule.lateFeeUnit]})
                  </dd>
                </div>
                <div>
                  <dt>Additional charge</dt>
                  <dd>
                    {rule.additionalChargeAmount > 0
                      ? `${formatCurrency(rule.additionalChargeAmount)} (${rule.additionalChargeDescription})`
                      : 'None'}
                  </dd>
                </div>
              </dl>
            </article>
          ))}
        </div>
      )}
    </section>
  )
}
