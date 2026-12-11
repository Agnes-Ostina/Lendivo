import type { ProviderType, VerificationStatus } from '../types/provider'

interface VerificationStatusBannerProps {
  providerType: ProviderType
  status: VerificationStatus
  eligibleToPublishListings: boolean
}

export function VerificationStatusBanner({
  providerType,
  status,
  eligibleToPublishListings,
}: VerificationStatusBannerProps) {
  if (status === 'APPROVED') {
    return (
      <div className="verification-banner verification-approved" role="status">
        <div className="verification-banner-head">
          <span className="status-pill status-pill-approved">Approved</span>
          <strong>Profile verified</strong>
        </div>
        <p className="verification-banner-copy">
          Your provider profile has been approved by a Lendivo administrator.
          {eligibleToPublishListings
            ? ' Your account is eligible to publish rental listings once listing tools are enabled.'
            : ''}
        </p>
      </div>
    )
  }

  if (status === 'REJECTED') {
    return (
      <div className="verification-banner verification-rejected" role="alert">
        <div className="verification-banner-head">
          <span className="status-pill status-pill-rejected">Rejected</span>
          <strong>Additional attention needed</strong>
        </div>
        <p className="verification-banner-copy">
          Your profile was not approved in its current state. Please review your contact details,
          location information{providerType === 'INDIVIDUAL_LENDER' ? ', and NIC number format' : ''}{' '}
          below and save any needed corrections. Listings cannot be published while rejected.
        </p>
      </div>
    )
  }

  if (status === 'NOT_REQUIRED') {
    return (
      <div className="verification-banner verification-complete" role="status">
        <div className="verification-banner-head">
          <span className="status-pill status-pill-complete">Onboarding complete</span>
          <strong>No administrator approval required</strong>
        </div>
        <p className="verification-banner-copy">
          Your Relocation Seller profile is saved and active. Relocation seller accounts do not
          require manual shop or lender approval.
        </p>
      </div>
    )
  }

  return (
    <div className="verification-banner verification-pending" role="status">
      <div className="verification-banner-head">
        <span className="status-pill status-pill-pending">Pending review</span>
        <strong>Awaiting administrator review</strong>
      </div>
      <p className="verification-banner-copy">
        {providerType === 'SHOP_OWNER'
          ? 'Your shop profile has been submitted for administrator approval. You can update your details below while awaiting review; rental listings remain locked until approved.'
          : 'Your individual lender profile has been submitted for manual administrator review. You can update your details below while awaiting review; rental listings remain locked until approved.'}
      </p>
    </div>
  )
}
