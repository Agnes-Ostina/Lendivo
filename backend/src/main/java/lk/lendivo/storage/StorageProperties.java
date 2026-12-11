package lk.lendivo.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "lendivo.storage.s3")
public class StorageProperties {

    private String endpoint = "http://localhost:9000";
    private String bucket = "lendivo-uploads";
    private String accessKey;
    private String secretKey;
    private String region = "us-east-1";
    private long presignedUrlExpirationSeconds = 900L;
    private long maxImageSizeBytes = 5L * 1024 * 1024;

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public String getBucket() {
        return bucket;
    }

    public void setBucket(String bucket) {
        this.bucket = bucket;
    }

    public String getAccessKey() {
        return accessKey;
    }

    public void setAccessKey(String accessKey) {
        this.accessKey = accessKey;
    }

    public String getSecretKey() {
        return secretKey;
    }

    public void setSecretKey(String secretKey) {
        this.secretKey = secretKey;
    }

    public String getRegion() {
        return region;
    }

    public void setRegion(String region) {
        this.region = region;
    }

    public long getPresignedUrlExpirationSeconds() {
        return presignedUrlExpirationSeconds;
    }

    public void setPresignedUrlExpirationSeconds(long presignedUrlExpirationSeconds) {
        this.presignedUrlExpirationSeconds = presignedUrlExpirationSeconds;
    }

    public long getMaxImageSizeBytes() {
        return maxImageSizeBytes;
    }

    public void setMaxImageSizeBytes(long maxImageSizeBytes) {
        this.maxImageSizeBytes = maxImageSizeBytes;
    }
}
