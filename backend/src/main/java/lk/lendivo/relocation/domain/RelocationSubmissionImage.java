package lk.lendivo.relocation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.identity.domain.User;

@Entity
@Table(name = "relocation_submission_images")
public class RelocationSubmissionImage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false, updatable = false)
    private RelocationSubmission submission;

    @Column(name = "object_key", nullable = false, updatable = false, unique = true, length = 512)
    private String objectKey;

    @Column(name = "original_filename", nullable = false, updatable = false, length = 255)
    private String originalFilename;

    @Column(name = "content_type", nullable = false, updatable = false, length = 100)
    private String contentType;

    @Column(name = "file_size_bytes", nullable = false, updatable = false)
    private long fileSizeBytes;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "uploaded_by_user_id", nullable = false, updatable = false)
    private User uploadedByUser;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private Instant uploadedAt;

    protected RelocationSubmissionImage() {
    }

    public RelocationSubmissionImage(
            RelocationSubmission submission,
            String objectKey,
            String originalFilename,
            String contentType,
            long fileSizeBytes,
            int sortOrder,
            User uploadedByUser
    ) {
        this.submission = submission;
        this.objectKey = objectKey;
        this.originalFilename = originalFilename;
        this.contentType = contentType;
        this.fileSizeBytes = fileSizeBytes;
        this.sortOrder = sortOrder;
        this.uploadedByUser = uploadedByUser;
    }

    @PrePersist
    void prePersist() {
        if (this.uploadedAt == null) {
            this.uploadedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public RelocationSubmission getSubmission() {
        return submission;
    }

    public String getObjectKey() {
        return objectKey;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public String getContentType() {
        return contentType;
    }

    public long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public User getUploadedByUser() {
        return uploadedByUser;
    }

    public Instant getUploadedAt() {
        return uploadedAt;
    }
}
