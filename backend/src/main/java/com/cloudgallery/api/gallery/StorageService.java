package com.cloudgallery.api.gallery;

import com.cloudgallery.api.config.AppProperties;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * Talks to the private S3 bucket on AWS. The browser never gets bucket access:
 * it only receives short-lived presigned URLs for one object.
 */
@Service
public class StorageService {

    public static final Map<String, String> ALLOWED_TYPES = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png");

    private static final Duration UPLOAD_TTL = Duration.ofMinutes(10);
    private static final Duration VIEW_TTL = Duration.ofMinutes(30);

    private final S3Presigner presigner;
    private final S3Client s3;
    private final String bucket;

    public StorageService(S3Presigner presigner, S3Client s3, AppProperties props) {
        this.presigner = presigner;
        this.s3 = s3;
        this.bucket = props.aws().bucket();
    }

    /** uploads/{ownerId}/{photoId}.{ext} - the Lambda is triggered on the "uploads/" prefix. */
    public static String objectKey(String ownerId, String photoId, String contentType) {
        return "uploads/" + ownerId + "/" + photoId + "." + ALLOWED_TYPES.get(contentType);
    }

    /** thumbnails/{ownerId}/{photoId}.jpg - the key the Lambda writes (see lambda PhotoKey). */
    public static String thumbnailKey(String ownerId, String photoId) {
        return "thumbnails/" + ownerId + "/" + photoId + ".jpg";
    }

    /** Deletes the objects; keys that do not exist are ignored by S3. */
    public void deleteObjects(List<String> keys) {
        for (String key : keys) {
            s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
        }
    }

    public String presignUpload(String key, String contentType) {
        PutObjectRequest put = PutObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .contentType(contentType)
                .build();
        return presigner.presignPutObject(PutObjectPresignRequest.builder()
                        .signatureDuration(UPLOAD_TTL)
                        .putObjectRequest(put)
                        .build())
                .url()
                .toString();
    }

    public String presignView(String key) {
        if (key == null) {
            return null;
        }
        GetObjectRequest get = GetObjectRequest.builder().bucket(bucket).key(key).build();
        return presigner.presignGetObject(GetObjectPresignRequest.builder()
                        .signatureDuration(VIEW_TTL)
                        .getObjectRequest(get)
                        .build())
                .url()
                .toString();
    }
}
