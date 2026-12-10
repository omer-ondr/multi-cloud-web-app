package com.cloudgallery.api.config;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.sts.StsClient;
import software.amazon.awssdk.services.sts.auth.StsAssumeRoleWithWebIdentityCredentialsProvider;
import software.amazon.awssdk.services.sts.model.AssumeRoleWithWebIdentityRequest;

/**
 * Cross-cloud identity: Google Cloud -> AWS without any stored AWS keys.
 *
 * On Cloud Run the service account gets a Google-signed OIDC ID token from the
 * metadata server. AWS STS trusts accounts.google.com and exchanges that token
 * for short-lived credentials of an IAM role (AssumeRoleWithWebIdentity).
 * The IAM role's trust policy only accepts our service account's unique id.
 *
 * Locally (AWS_ROLE_ARN empty) the normal AWS credential chain is used,
 * e.g. your own `aws sso login` / profile.
 */
@Configuration
public class AwsConfig {

    private static final Logger log = LoggerFactory.getLogger(AwsConfig.class);
    private static final String METADATA_IDENTITY_URL =
            "http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/identity";

    @Bean
    AwsCredentialsProvider awsCredentialsProvider(AppProperties props) {
        String roleArn = props.aws().roleArn();
        if (roleArn == null || roleArn.isBlank()) {
            log.info("AWS_ROLE_ARN not set: using the default AWS credential chain");
            return DefaultCredentialsProvider.builder().build();
        }
        log.info("Using Google identity -> AWS web identity federation for role {}", roleArn);

        StsClient sts = StsClient.builder()
                .region(Region.of(props.aws().region()))
                // AssumeRoleWithWebIdentity is an unsigned call; the Google token is the proof.
                .credentialsProvider(AnonymousCredentialsProvider.create())
                .build();

        String audience = props.aws().webIdentityAudience();
        return StsAssumeRoleWithWebIdentityCredentialsProvider.builder()
                .stsClient(sts)
                .refreshRequest(() -> AssumeRoleWithWebIdentityRequest.builder()
                        .roleArn(roleArn)
                        .roleSessionName("cloud-run-api")
                        .webIdentityToken(fetchGoogleIdToken(audience))
                        .build())
                .build();
    }

    @Bean(destroyMethod = "close")
    S3Presigner s3Presigner(AppProperties props, AwsCredentialsProvider credentialsProvider) {
        return S3Presigner.builder()
                .region(Region.of(props.aws().region()))
                .credentialsProvider(credentialsProvider)
                .build();
    }

    /** Used only to delete objects; uploads and downloads go straight from the browser via presigned URLs. */
    @Bean(destroyMethod = "close")
    S3Client s3Client(AppProperties props, AwsCredentialsProvider credentialsProvider) {
        return S3Client.builder()
                .region(Region.of(props.aws().region()))
                .credentialsProvider(credentialsProvider)
                .build();
    }

    /** Asks the Cloud Run metadata server for an ID token of the runtime service account. */
    static String fetchGoogleIdToken(String audience) {
        String url = METADATA_IDENTITY_URL + "?format=full&audience="
                + URLEncoder.encode(audience, StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("Metadata-Flavor", "Google")
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
        try {
            HttpResponse<String> response = HttpClient.newHttpClient()
                    .send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("Metadata server returned " + response.statusCode());
            }
            return response.body().trim();
        } catch (IOException e) {
            throw new IllegalStateException("Could not reach the GCP metadata server", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while fetching Google ID token", e);
        }
    }
}
