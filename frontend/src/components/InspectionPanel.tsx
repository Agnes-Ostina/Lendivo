import { useRef, useState, type ChangeEvent, type FormEvent } from 'react'
import { ConfirmDialog } from './ConfirmDialog'
import {
  INSPECTION_STATUS_LABELS,
  inspectionStatusPillClass,
  MAX_EVIDENCE_PER_INSPECTION,
  validateInspectionEvidenceFiles,
  type ConditionInspection,
  type InspectionType,
  type UpdateInspectionInput,
} from '../types/inspection'

interface InspectionPanelProps {
  type: InspectionType
  inspection: ConditionInspection | null
  canCreate: boolean
  canManage: boolean
  canUploadEvidence: boolean
  canAcknowledgeAsCustomer: boolean
  canAcknowledgeAsProvider: boolean
  disabledReason?: string | null
  busy: boolean
  onCreate: () => Promise<void>
  onUpdate: (inspectionId: string, input: UpdateInspectionInput) => Promise<void>
  onUploadEvidence: (inspectionId: string, files: File[], caption?: string) => Promise<void>
  onComplete: (inspectionId: string) => Promise<void>
  onAcknowledgeCustomer: (inspectionId: string, note?: string) => Promise<void>
  onAcknowledgeProvider: (inspectionId: string, note?: string) => Promise<void>
}

export function InspectionPanel({
  type,
  inspection,
  canCreate,
  canManage,
  canUploadEvidence,
  canAcknowledgeAsCustomer,
  canAcknowledgeAsProvider,
  disabledReason,
  busy,
  onCreate,
  onUpdate,
  onUploadEvidence,
  onComplete,
  onAcknowledgeCustomer,
  onAcknowledgeProvider,
}: InspectionPanelProps) {
  const label = type === 'PICKUP' ? 'Pickup inspection' : 'Return inspection'
  const inputIdPrefix = type.toLowerCase()

  const fileInputRef = useRef<HTMLInputElement | null>(null)
  const [observedCondition, setObservedCondition] = useState(inspection?.observedCondition ?? '')
  const [conditionNotes, setConditionNotes] = useState(inspection?.conditionNotes ?? '')
  const [missingAccessories, setMissingAccessories] = useState(
    inspection?.missingAccessories ?? '',
  )
  const [remarks, setRemarks] = useState(inspection?.remarks ?? '')
  const [caption, setCaption] = useState('')
  const [fileError, setFileError] = useState<string | null>(null)
  const [ackNote, setAckNote] = useState('')
  const [showCompleteConfirm, setShowCompleteConfirm] = useState(false)

  const handleSaveDetails = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!inspection) return
    await onUpdate(inspection.id, {
      observedCondition,
      conditionNotes,
      missingAccessories,
      remarks,
    })
  }

  const handleFilesSelected = async (event: ChangeEvent<HTMLInputElement>) => {
    if (!inspection) return
    const files = event.target.files ? Array.from(event.target.files) : []
    if (files.length === 0) return

    const err = validateInspectionEvidenceFiles(files, inspection.evidence.length)
    if (err) {
      setFileError(err)
      if (fileInputRef.current) fileInputRef.current.value = ''
      return
    }
    setFileError(null)
    await onUploadEvidence(inspection.id, files, caption)
    setCaption('')
    if (fileInputRef.current) fileInputRef.current.value = ''
  }

  if (!inspection) {
    return (
      <div className="account-panel inspection-card">
        <div className="shop-detail-head">
          <div>
            <h2 className="panel-title">{label}</h2>
            <p className="field-hint">
              {type === 'PICKUP'
                ? 'Document item condition and photo evidence before customer handover.'
                : 'Document returned item condition and photo evidence separately from pickup.'}
            </p>
          </div>
          <span className="status-pill status-pill-rejected">Not Started</span>
        </div>

        {disabledReason ? (
          <p className="field-hint">{disabledReason}</p>
        ) : canCreate ? (
          <div className="panel-actions">
            <button
              type="button"
              className="btn btn-primary btn-sm"
              onClick={() => void onCreate()}
              disabled={busy}
            >
              {busy ? 'Starting...' : `Start ${label.toLowerCase()}`}
            </button>
          </div>
        ) : (
          <p className="field-hint">
            The provider has not started the {label.toLowerCase()} for this item yet.
          </p>
        )}
      </div>
    )
  }

  const isCompleted = inspection.status === 'COMPLETED'
  const editable = canManage && !isCompleted
  const uploadable =
    canUploadEvidence && !isCompleted && inspection.evidence.length < MAX_EVIDENCE_PER_INSPECTION

  return (
    <div className="account-panel inspection-card">
      <div className="shop-detail-head">
        <div>
          <div className="shop-detail-title-row">
            <h2 className="panel-title">{label}</h2>
            <span className={inspectionStatusPillClass(inspection.status)}>
              {INSPECTION_STATUS_LABELS[inspection.status]}
            </span>
          </div>
          <p className="field-hint">
            Started by {inspection.initiatedByName}
            {inspection.completedAt
              ? ` · Completed ${new Date(inspection.completedAt).toLocaleString()}`
              : ''}
          </p>
        </div>

        {editable && (
          <button
            type="button"
            className="btn btn-primary btn-sm"
            onClick={() => setShowCompleteConfirm(true)}
            disabled={busy}
          >
            Complete {label.toLowerCase()}
          </button>
        )}
      </div>

      {editable ? (
        <form className="auth-form" onSubmit={handleSaveDetails} noValidate>
          <div className="field-group">
            <label className="field-label" htmlFor={`${inputIdPrefix}-observed`}>
              Observed condition
            </label>
            <input
              id={`${inputIdPrefix}-observed`}
              type="text"
              className="field-input"
              value={observedCondition}
              onChange={(e) => setObservedCondition(e.target.value)}
              placeholder="e.g. Clean body, powers on normally, lens scratch-free"
              disabled={busy}
            />
          </div>

          <div className="field-group">
            <label className="field-label" htmlFor={`${inputIdPrefix}-notes`}>
              Condition notes
            </label>
            <textarea
              id={`${inputIdPrefix}-notes`}
              className="field-input field-textarea"
              rows={2}
              value={conditionNotes}
              onChange={(e) => setConditionNotes(e.target.value)}
              placeholder="Detailed handover or return observations..."
              disabled={busy}
            />
          </div>

          <div className="form-grid">
            <div className="field-group">
              <label className="field-label" htmlFor={`${inputIdPrefix}-missing`}>
                Missing accessories
              </label>
              <input
                id={`${inputIdPrefix}-missing`}
                type="text"
                className="field-input"
                value={missingAccessories}
                onChange={(e) => setMissingAccessories(e.target.value)}
                placeholder="e.g. None or lens hood missing"
                disabled={busy}
              />
            </div>

            <div className="field-group">
              <label className="field-label" htmlFor={`${inputIdPrefix}-remarks`}>
                Additional remarks
              </label>
              <input
                id={`${inputIdPrefix}-remarks`}
                type="text"
                className="field-input"
                value={remarks}
                onChange={(e) => setRemarks(e.target.value)}
                placeholder="Any extra handover/return notes"
                disabled={busy}
              />
            </div>
          </div>

          <div className="panel-actions">
            <button type="submit" className="btn btn-secondary btn-sm" disabled={busy}>
              {busy ? 'Saving...' : `Save ${type.toLowerCase()} notes`}
            </button>
          </div>
        </form>
      ) : (
        <dl className="account-details shop-details-grid">
          <div>
            <dt>Observed condition</dt>
            <dd>{inspection.observedCondition || 'Not recorded'}</dd>
          </div>
          <div>
            <dt>Missing accessories</dt>
            <dd>{inspection.missingAccessories || 'None recorded'}</dd>
          </div>
          <div className="detail-span-full">
            <dt>Condition notes</dt>
            <dd>{inspection.conditionNotes || 'No additional notes'}</dd>
          </div>
          {inspection.remarks && (
            <div className="detail-span-full">
              <dt>Remarks</dt>
              <dd>{inspection.remarks}</dd>
            </div>
          )}
        </dl>
      )}

      <div className="condition-summary-block">
        <div className="shop-detail-head">
          <div>
            <h3 className="panel-title">
              Photo evidence ({inspection.evidence.length}/{MAX_EVIDENCE_PER_INSPECTION})
            </h3>
            <p className="field-hint">
              Private condition photos stored in Silo and served via signed URLs.
            </p>
          </div>
        </div>

        {uploadable && (
          <div className="evidence-upload-bar">
            <input
              id={`${inputIdPrefix}-caption`}
              type="text"
              className="field-input"
              value={caption}
              onChange={(e) => setCaption(e.target.value)}
              placeholder="Optional photo caption (e.g. Front view)"
              disabled={busy}
            />
            <label
              className="btn btn-secondary btn-sm upload-btn-label"
              htmlFor={`${inputIdPrefix}-evidence-upload`}
            >
              {busy ? 'Uploading...' : `Upload ${type.toLowerCase()} photos`}
            </label>
            <input
              ref={fileInputRef}
              id={`${inputIdPrefix}-evidence-upload`}
              type="file"
              accept="image/jpeg,image/png,image/webp"
              multiple
              className="sr-only"
              onChange={handleFilesSelected}
              disabled={busy}
            />
          </div>
        )}

        {fileError && (
          <div className="alert alert-error" role="alert">
            {fileError}
          </div>
        )}

        {inspection.evidence.length === 0 ? (
          <p className="field-hint">
            No {type.toLowerCase()} evidence photos uploaded yet. At least one photo is required to
            complete the inspection.
          </p>
        ) : (
          <div className="item-image-grid">
            {inspection.evidence.map((ev) => (
              <div key={ev.id} className="item-image-card">
                <div className="item-image-thumb-wrap">
                  <img
                    src={ev.accessUrl}
                    alt={ev.caption || ev.originalFilename}
                    className="item-image-thumb"
                    loading="lazy"
                  />
                </div>
                <div className="item-image-meta">
                  <span className="item-image-name" title={ev.originalFilename}>
                    {ev.caption || ev.originalFilename}
                  </span>
                  <span className="item-image-size">
                    By {ev.uploadedByName} · {new Date(ev.uploadedAt).toLocaleString()}
                  </span>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>

      {isCompleted && (
        <div className="condition-summary-block">
          <h3 className="panel-title">Acknowledgements</h3>
          <div className="ack-grid">
            <div className="ack-box">
              <div className="shop-detail-title-row">
                <strong>Customer acknowledgement</strong>
                <span
                  className={
                    inspection.customerAcknowledgement
                      ? 'status-pill status-pill-approved'
                      : 'status-pill status-pill-pending'
                  }
                >
                  {inspection.customerAcknowledgement ? 'Acknowledged' : 'Pending'}
                </span>
              </div>
              {inspection.customerAcknowledgement ? (
                <p className="field-hint">
                  {inspection.customerAcknowledgement.acknowledgedByName} ·{' '}
                  {new Date(inspection.customerAcknowledgement.acknowledgedAt).toLocaleString()}
                  {inspection.customerAcknowledgement.note
                    ? ` — "${inspection.customerAcknowledgement.note}"`
                    : ''}
                </p>
              ) : (
                <p className="field-hint">Awaiting customer acknowledgement.</p>
              )}
            </div>

            <div className="ack-box">
              <div className="shop-detail-title-row">
                <strong>Provider acknowledgement</strong>
                <span
                  className={
                    inspection.providerAcknowledgement
                      ? 'status-pill status-pill-approved'
                      : 'status-pill status-pill-pending'
                  }
                >
                  {inspection.providerAcknowledgement ? 'Acknowledged' : 'Pending'}
                </span>
              </div>
              {inspection.providerAcknowledgement ? (
                <p className="field-hint">
                  {inspection.providerAcknowledgement.acknowledgedByName} ·{' '}
                  {new Date(inspection.providerAcknowledgement.acknowledgedAt).toLocaleString()}
                  {inspection.providerAcknowledgement.note
                    ? ` — "${inspection.providerAcknowledgement.note}"`
                    : ''}
                </p>
              ) : (
                <p className="field-hint">Awaiting provider acknowledgement.</p>
              )}
            </div>
          </div>

          {((canAcknowledgeAsCustomer && !inspection.customerAcknowledgement) ||
            (canAcknowledgeAsProvider && !inspection.providerAcknowledgement)) && (
            <div className="ack-action-row">
              <input
                id={`${inputIdPrefix}-ack-note`}
                type="text"
                className="field-input"
                value={ackNote}
                onChange={(e) => setAckNote(e.target.value)}
                placeholder="Optional acknowledgement remark..."
                disabled={busy}
              />
              {canAcknowledgeAsCustomer && !inspection.customerAcknowledgement && (
                <button
                  type="button"
                  className="btn btn-primary btn-sm"
                  onClick={async () => {
                    await onAcknowledgeCustomer(inspection.id, ackNote)
                    setAckNote('')
                  }}
                  disabled={busy}
                >
                  Acknowledge {type.toLowerCase()} (Customer)
                </button>
              )}
              {canAcknowledgeAsProvider && !inspection.providerAcknowledgement && (
                <button
                  type="button"
                  className="btn btn-primary btn-sm"
                  onClick={async () => {
                    await onAcknowledgeProvider(inspection.id, ackNote)
                    setAckNote('')
                  }}
                  disabled={busy}
                >
                  Acknowledge {type.toLowerCase()} (Provider)
                </button>
              )}
            </div>
          )}
        </div>
      )}

      {showCompleteConfirm && (
        <ConfirmDialog
          title={`Complete ${label.toLowerCase()}?`}
          message={`Once completed, ${label.toLowerCase()} notes and photos are locked so both parties can review and acknowledge them.`}
          confirmLabel={`Complete ${label.toLowerCase()}`}
          confirmingLabel="Completing..."
          confirmVariant="primary"
          confirming={busy}
          onConfirm={async () => {
            await onComplete(inspection.id)
            setShowCompleteConfirm(false)
          }}
          onCancel={() => setShowCompleteConfirm(false)}
        />
      )}
    </div>
  )
}
