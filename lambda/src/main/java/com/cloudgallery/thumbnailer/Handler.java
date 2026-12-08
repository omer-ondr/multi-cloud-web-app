package com.cloudgallery.thumbnailer;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;

/**
 * Triggered by S3 "ObjectCreated" events on the uploads/ prefix (not by HTTP).
 *
 * 1. downloads the uploaded image from the private bucket
 * 2. writes a 320px JPEG thumbnail to thumbnails/{ownerId}/{photoId}.jpg
 * 3. calls the API on Google Cloud Run (POST /internal/thumbnail-ready),
 *    signed with an HMAC secret read from AWS Secrets Manager
 *
 * Environment: API_BASE_URL, CALLBACK_SECRET_ARN (AWS_REGION is set by Lambda).
 */
public class Handler implements RequestHandler<Map<String, Object>, String> {

    static {
        System.setProperty("java.awt.headless", "true");
    }

    private static final S3Client S3 = S3Client.builder()
            .httpClientBuilder(UrlConnectionHttpClient.builder())
            .build();
    private static final SecretsManagerClient SECRETS = SecretsManagerClient.builder()
            .httpClientBuilder(UrlConnectionHttpClient.builder())
            .build();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private static volatile String cachedSecret;

    @Override
    @SuppressWarnings("unchecked")
    public String handleRequest(Map<String, Object> event, Context context) {
        List<Map<String, Object>> records = (List<Map<String, Object>>) event.getOrDefault("Records", List.of());
        int processed = 0;
        for (Map<String, Object> record : records) {
            Map<String, Object> s3 = (Map<String, Object>) record.get("s3");
            String bucket = (String) ((Map<String, Object>) s3.get("bucket")).get("name");
            String rawKey = (String) ((Map<String, Object>) s3.get("object")).get("key");
            // S3 event keys are URL-encoded ("+" for spaces).
            String key = URLDecoder.decode(rawKey, StandardCharsets.UTF_8);
            try {
                process(bucket, key, context);
                processed++;
            } catch (IOException | InterruptedException e) {
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                // Throwing makes Lambda retry the async invocation (twice by default).
                throw new IllegalStateException("Failed to process " + key, e);
            }
        }
        return "processed " + processed;
    }

    private void process(String bucket, String key, Context context) throws IOException, InterruptedException {
        PhotoKey photoKey = PhotoKey.parse(key);
        if (photoKey == null) {
            context.getLogger().log("Skipping unexpected key: " + key);
            return;
        }

        ResponseBytes<GetObjectResponse> original = S3.getObjectAsBytes(
                GetObjectRequest.builder().bucket(bucket).key(key).build());
        byte[] thumbnail = Thumbnails.toJpegThumbnail(original.asByteArray(), 320);

        String thumbnailKey = photoKey.thumbnailKey();
        S3.putObject(PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(thumbnailKey)
                        .contentType("image/jpeg")
                        .build(),
                RequestBody.fromBytes(thumbnail));
        context.getLogger().log("Wrote " + thumbnailKey + " (" + thumbnail.length + " bytes)");

        notifyApi(photoKey.photoId(), key, thumbnailKey, context);
    }

    private void notifyApi(String photoId, String key, String thumbnailKey, Context context)
            throws IOException, InterruptedException {
        String body = "{\"photoId\":\"" + photoId + "\",\"key\":\"" + key + "\",\"thumbnailKey\":\""
                + thumbnailKey + "\"}";
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        String signature = Signer.sign(secret(), timestamp, body);

        HttpRequest request = HttpRequest.newBuilder(URI.create(env("API_BASE_URL") + "/internal/thumbnail-ready"))
                .timeout(Duration.ofSeconds(30)) // Cloud Run may need a cold start
                .header("Content-Type", "application/json")
                .header("X-Timestamp", timestamp)
                .header("X-Signature", signature)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        context.getLogger().log("API callback status " + response.statusCode());
        if (response.statusCode() >= 500) {
            throw new IOException("API callback failed with " + response.statusCode());
        }
    }

    private static String secret() {
        String value = cachedSecret;
        if (value == null) {
            value = SECRETS.getSecretValue(GetSecretValueRequest.builder()
                    .secretId(env("CALLBACK_SECRET_ARN"))
                    .build()).secretString();
            cachedSecret = value;
        }
        return value;
    }

    private static String env(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing environment variable " + name);
        }
        return value;
    }
}
