package com.cloudgallery.api.gallery;

import com.cloudgallery.api.config.AppProperties;
import com.cloudgallery.api.gallery.Models.ThumbnailReady;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AWS -> Google Cloud direction: the thumbnail Lambda calls this endpoint when
 * it has finished. Authenticated with an HMAC signature, not a user token.
 */
@RestController
@RequestMapping("/internal")
public class CallbackController {

    private static final Logger log = LoggerFactory.getLogger(CallbackController.class);

    private final GalleryRepository repository;
    private final ObjectMapper objectMapper;
    private final String secret;

    public CallbackController(GalleryRepository repository, ObjectMapper objectMapper, AppProperties props) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.secret = props.callback().hmacSecret();
    }

    @PostMapping("/thumbnail-ready")
    public ResponseEntity<Void> thumbnailReady(
            @RequestHeader(value = "X-Timestamp", required = false) String timestamp,
            @RequestHeader(value = "X-Signature", required = false) String signature,
            @RequestBody String body) throws IOException {

        if (!HmacVerifier.verify(secret, timestamp, body, signature, Instant.now())) {
            log.warn("Rejected thumbnail callback with an invalid signature");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        ThumbnailReady event = objectMapper.readValue(body, ThumbnailReady.class);
        if (repository.findPhoto(event.photoId()).isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        repository.markThumbnailReady(event.photoId(), event.thumbnailKey());
        log.info("Thumbnail ready for photo {}", event.photoId());
        return ResponseEntity.noContent().build();
    }
}
