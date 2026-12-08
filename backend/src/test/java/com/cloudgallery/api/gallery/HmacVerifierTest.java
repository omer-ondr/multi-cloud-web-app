package com.cloudgallery.api.gallery;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class HmacVerifierTest {

    private static final String SECRET = "test-secret";
    private static final String BODY = "{\"photoId\":\"abc\"}";

    @Test
    void acceptsValidSignature() {
        Instant now = Instant.ofEpochSecond(1_800_000_000L);
        String ts = Long.toString(now.getEpochSecond());
        String sig = HmacVerifier.sign(SECRET, ts, BODY);
        assertTrue(HmacVerifier.verify(SECRET, ts, BODY, sig, now));
    }

    @Test
    void rejectsTamperedBody() {
        Instant now = Instant.ofEpochSecond(1_800_000_000L);
        String ts = Long.toString(now.getEpochSecond());
        String sig = HmacVerifier.sign(SECRET, ts, BODY);
        assertFalse(HmacVerifier.verify(SECRET, ts, "{\"photoId\":\"xyz\"}", sig, now));
    }

    @Test
    void rejectsOldTimestamp() {
        Instant signedAt = Instant.ofEpochSecond(1_800_000_000L);
        String ts = Long.toString(signedAt.getEpochSecond());
        String sig = HmacVerifier.sign(SECRET, ts, BODY);
        assertFalse(HmacVerifier.verify(SECRET, ts, BODY, sig, signedAt.plusSeconds(600)));
    }

    @Test
    void rejectsMissingSecret() {
        assertFalse(HmacVerifier.verify("", "1", BODY, "00", Instant.now()));
    }
}
