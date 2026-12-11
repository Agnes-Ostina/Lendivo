package lk.lendivo.storage;

import jakarta.annotation.PreDestroy;
import java.net.URI;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

@Service
@EnableConfigurationProperties(StorageProperties.class)
public class S3ObjectStorageService implements ObjectStorageService {

    private static final Logger log = LoggerFactory.getLogger(S3ObjectStorageService.class);

    private final StorageProperties properties;
    private volatile S3Client s3Client;
    private volatile S3Presigner s3Presigner;

    public S3ObjectStorageService(StorageProperties properties) {
        this.properties = properties;
    }

    @Override
    public void putObject(String objectKey, byte[] content, String contentType) {
        try {
            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(requireBucket())
                    .key(objectKey)
                    .contentType(contentType)
                    .contentLength((long) content.length)
                    .build();
            getClient().putObject(request, RequestBody.fromBytes(content));
        } catch (StorageException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Failed to upload object key '{}' to storage", objectKey, ex);
            throw new StorageException("Failed to upload image to object storage.", ex);
        }
    }

    @Override
    public void deleteObject(String objectKey) {
        try {
            DeleteObjectRequest request = DeleteObjectRequest.builder()
                    .bucket(requireBucket())
                    .key(objectKey)
                    .build();
            getClient().deleteObject(request);
        } catch (StorageException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Failed to delete object key '{}' from storage", objectKey, ex);
            throw new StorageException("Failed to delete image from object storage.", ex);
        }
    }

    @Override
    public String generatePresignedGetUrl(String objectKey) {
        try {
            GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                    .bucket(requireBucket())
                    .key(objectKey)
                    .build();

            long ttlSeconds = Math.max(60L, properties.getPresignedUrlExpirationSeconds());
            GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                    .signatureDuration(Duration.ofSeconds(ttlSeconds))
                    .getObjectRequest(getObjectRequest)
                    .build();

            return getPresigner().presignGetObject(presignRequest).url().toString();
        } catch (StorageException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Failed to generate presigned URL for object key '{}'", objectKey, ex);
            throw new StorageException("Failed to generate image access URL.", ex);
        }
    }

    @PreDestroy
    void closeClients() {
        if (s3Client != null) {
            s3Client.close();
        }
        if (s3Presigner != null) {
            s3Presigner.close();
        }
    }

    private S3Client getClient() {
        if (s3Client == null) {
            synchronized (this) {
                if (s3Client == null) {
                    validateCredentials();
                    s3Client = S3Client.builder()
                            .endpointOverride(URI.create(properties.getEndpoint().trim()))
                            .region(Region.of(properties.getRegion().trim()))
                            .credentialsProvider(credentialsProvider())
                            .forcePathStyle(true)
                            .build();
                }
            }
        }
        return s3Client;
    }

    private S3Presigner getPresigner() {
        if (s3Presigner == null) {
            synchronized (this) {
                if (s3Presigner == null) {
                    validateCredentials();
                    s3Presigner = S3Presigner.builder()
                            .endpointOverride(URI.create(properties.getEndpoint().trim()))
                            .region(Region.of(properties.getRegion().trim()))
                            .credentialsProvider(credentialsProvider())
                            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                            .build();
                }
            }
        }
        return s3Presigner;
    }

    private StaticCredentialsProvider credentialsProvider() {
        return StaticCredentialsProvider.create(
                AwsBasicCredentials.create(properties.getAccessKey(), properties.getSecretKey())
        );
    }

    private String requireBucket() {
        if (properties.getBucket() == null || properties.getBucket().isBlank()) {
            throw new StorageException("Object storage bucket is not configured.");
        }
        return properties.getBucket().trim();
    }

    private void validateCredentials() {
        if (properties.getEndpoint() == null || properties.getEndpoint().isBlank()
                || properties.getAccessKey() == null || properties.getAccessKey().isBlank()
                || properties.getSecretKey() == null || properties.getSecretKey().isBlank()) {
            throw new StorageException("Object storage credentials or endpoint are not configured.");
        }
    }
}
