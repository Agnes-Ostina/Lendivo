package lk.lendivo.catalogue.domain;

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

@Entity
@Table(name = "rental_item_images")
public class RentalItemImage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rental_item_id", nullable = false, updatable = false)
    private RentalItem rentalItem;

    @Column(name = "object_key", nullable = false, unique = true, updatable = false, length = 512)
    private String objectKey;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "file_size", nullable = false)
    private long fileSize;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private Instant uploadedAt;

    protected RentalItemImage() {
    }

    public RentalItemImage(
            RentalItem rentalItem,
            String objectKey,
            String originalFilename,
            String contentType,
            long fileSize,
            int sortOrder
    ) {
        this.rentalItem = rentalItem;
        this.objectKey = objectKey;
        this.originalFilename = originalFilename;
        this.contentType = contentType;
        this.fileSize = fileSize;
        this.sortOrder = sortOrder;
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

    public RentalItem getRentalItem() {
        return rentalItem;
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

    public long getFileSize() {
        return fileSize;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public Instant getUploadedAt() {
        return uploadedAt;
    }
}
