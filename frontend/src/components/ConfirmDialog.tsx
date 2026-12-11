interface ConfirmDialogProps {
  title: string
  message: string
  confirmLabel: string
  confirmingLabel?: string
  confirmVariant?: 'danger' | 'primary'
  confirming?: boolean
  onConfirm: () => void
  onCancel: () => void
}

export function ConfirmDialog({
  title,
  message,
  confirmLabel,
  confirmingLabel = 'Processing...',
  confirmVariant = 'danger',
  confirming = false,
  onConfirm,
  onCancel,
}: ConfirmDialogProps) {
  return (
    <div className="confirm-backdrop" role="dialog" aria-modal="true" aria-labelledby="confirm-title">
      <div className="confirm-dialog">
        <h2 id="confirm-title" className="confirm-title">
          {title}
        </h2>
        <p className="confirm-message">{message}</p>
        <div className="confirm-actions">
          <button
            type="button"
            className={`btn ${confirmVariant === 'primary' ? 'btn-primary' : 'btn-danger'}`}
            onClick={onConfirm}
            disabled={confirming}
          >
            {confirming ? confirmingLabel : confirmLabel}
          </button>
          <button
            type="button"
            className="btn btn-secondary"
            onClick={onCancel}
            disabled={confirming}
          >
            Cancel
          </button>
        </div>
      </div>
    </div>
  )
}
