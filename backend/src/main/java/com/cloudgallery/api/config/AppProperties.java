package com.cloudgallery.api.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * All runtime configuration comes from environment variables (see application.yml).
 * Nothing here is a secret except callback.hmacSecret, which Cloud Run injects
 * from Google Secret Manager at startup.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        Entra entra,
        Aws aws,
        Gcp gcp,
        Callback callback,
        List<String> corsAllowedOrigins) {

    /** Microsoft Entra ID tenant and the app registration whose tokens we accept. */
    public record Entra(String tenantId, String clientId) {}

    /** AWS side: upload bucket and the IAM role Cloud Run assumes with its Google identity. */
    public record Aws(String region, String bucket, String roleArn, String webIdentityAudience) {}

    public record Gcp(String projectId) {}

    /** Shared secret used to verify callbacks from the AWS Lambda function. */
    public record Callback(String hmacSecret) {}
}
