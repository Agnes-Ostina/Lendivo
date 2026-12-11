package lk.lendivo.storage;

public interface ObjectStorageService {

    void putObject(String objectKey, byte[] content, String contentType);

    void deleteObject(String objectKey);

    String generatePresignedGetUrl(String objectKey);
}
