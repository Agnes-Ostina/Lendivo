import { useRef, useState, type ChangeEvent } from 'react'
import {
  MAX_IMAGES_PER_ITEM,
  validateImageFiles,
  type RentalItemImage,
} from '../types/catalogue'

interface ItemImageManagerProps {
  images: RentalItemImage[]
  canModify: boolean
  uploading: boolean
  deletingImageId: string | null
  onUpload: (files: File[]) => Promise<void>
  onRequestDelete: (image: RentalItemImage) => void
}

function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

export function ItemImageManager({
  images,
  canModify,
  uploading,
  deletingImageId,
  onUpload,
  onRequestDelete,
}: ItemImageManagerProps) {
  const inputRef = useRef<HTMLInputElement | null>(null)
  const [validationError, setValidationError] = useState<string | null>(null)

  const remainingSlots = Math.max(0, MAX_IMAGES_PER_ITEM - images.length)

  const handleFileChange = async (event: ChangeEvent<HTMLInputElement>) => {
    const selected = event.target.files ? Array.from(event.target.files) : []
    if (selected.length === 0) {
      return
    }
    const error = validateImageFiles(selected, images.length)
    if (error) {
      setValidationError(error)
      if (inputRef.current) {
        inputRef.current.value = ''
      }
      return
    }

    setValidationError(null)
    await onUpload(selected)
    if (inputRef.current) {
      inputRef.current.value = ''
    }
  }

  return (
    <div className="account-panel">
      <div className="shop-detail-head">
        <div>
          <h3 className="panel-title">
            Item photos ({images.length}/{MAX_IMAGES_PER_ITEM})
          </h3>
          <p className="field-hint">
            JPEG, PNG, or WebP images up to 5 MB each. Stored privately and served via signed URLs.
          </p>
        </div>

        {canModify && remainingSlots > 0 && (
          <div>
            <label className="btn btn-secondary btn-sm upload-btn-label" htmlFor="item-image-upload">
              {uploading ? 'Uploading...' : 'Upload photos'}
            </label>
            <input
              ref={inputRef}
              id="item-image-upload"
              type="file"
              accept="image/jpeg,image/png,image/webp"
              multiple
              className="sr-only"
              onChange={handleFileChange}
              disabled={uploading}
            />
          </div>
        )}
      </div>

      {validationError && (
        <div className="alert alert-error" role="alert">
          {validationError}
        </div>
      )}

      {images.length === 0 ? (
        <p className="field-hint">No photos uploaded for this rental item yet.</p>
      ) : (
        <div className="item-image-grid">
          {images.map((image) => (
            <div key={image.id} className="item-image-card">
              <div className="item-image-thumb-wrap">
                <img
                  src={image.accessUrl}
                  alt={image.originalFilename}
                  className="item-image-thumb"
                  loading="lazy"
                />
              </div>
              <div className="item-image-meta">
                <span className="item-image-name" title={image.originalFilename}>
                  {image.originalFilename}
                </span>
                <span className="item-image-size">{formatFileSize(image.fileSize)}</span>
              </div>
              {canModify && (
                <button
                  type="button"
                  className="btn btn-danger-outline btn-sm"
                  onClick={() => onRequestDelete(image)}
                  disabled={deletingImageId === image.id || uploading}
                >
                  {deletingImageId === image.id ? 'Removing...' : 'Remove'}
                </button>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  )
}
