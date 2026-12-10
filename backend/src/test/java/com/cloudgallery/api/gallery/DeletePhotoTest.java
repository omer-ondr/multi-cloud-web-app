package com.cloudgallery.api.gallery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cloudgallery.api.gallery.GalleryRepository.AlbumDoc;
import com.cloudgallery.api.gallery.GalleryRepository.PhotoDoc;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

/**
 * DELETE /api/albums/{albumId}/photos/{photoId}.
 * Firestore and S3 are replaced by mocks: these tests check the ownership rules
 * and that the original, the thumbnail and the record are all removed.
 */
class DeletePhotoTest {

    private static final String OWNER = "owner-oid";
    private static final String ALBUM = "album-1";
    private static final String PHOTO = "photo-1";
    private static final String ORIGINAL = "uploads/owner-oid/photo-1.png";
    private static final String THUMBNAIL = "thumbnails/owner-oid/photo-1.jpg";

    private GalleryRepository repository;
    private StorageService storage;
    private GalleryController controller;

    @BeforeEach
    void setUp() {
        repository = mock(GalleryRepository.class);
        storage = mock(StorageService.class);
        controller = new GalleryController(repository, storage);
        when(repository.findAlbum(ALBUM)).thenReturn(Optional.of(new AlbumDoc(ALBUM, OWNER, "Trip", 1L)));
    }

    @Test
    void deletesOriginalThumbnailAndRecordOfOwnPhoto() {
        when(repository.findPhoto(PHOTO)).thenReturn(Optional.of(photo(ALBUM, OWNER, THUMBNAIL)));

        controller.deletePhoto(jwt(OWNER), ALBUM, PHOTO);

        verify(storage).deleteObjects(List.of(ORIGINAL, THUMBNAIL));
        verify(repository).deletePhoto(PHOTO);
    }

    @Test
    void deletesThumbnailKeyEvenWhilePhotoIsStillProcessing() {
        // The Lambda may not have reported back yet: thumbnailKey is still null in Firestore,
        // but the thumbnail's key is deterministic, so it is removed as well.
        when(repository.findPhoto(PHOTO)).thenReturn(Optional.of(photo(ALBUM, OWNER, null)));

        controller.deletePhoto(jwt(OWNER), ALBUM, PHOTO);

        verify(storage).deleteObjects(List.of(ORIGINAL, THUMBNAIL));
        verify(repository).deletePhoto(PHOTO);
    }

    @Test
    void returns404ForAnotherUsersAlbum() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> controller.deletePhoto(jwt("someone-else"), ALBUM, PHOTO));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
        verify(storage, never()).deleteObjects(any());
        verify(repository, never()).deletePhoto(anyString());
    }

    @Test
    void returns404WhenPhotoIsInAnotherAlbum() {
        when(repository.findPhoto(PHOTO)).thenReturn(Optional.of(photo("album-2", OWNER, THUMBNAIL)));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> controller.deletePhoto(jwt(OWNER), ALBUM, PHOTO));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
        verify(storage, never()).deleteObjects(any());
        verify(repository, never()).deletePhoto(anyString());
    }

    @Test
    void returns404WhenPhotoDoesNotExist() {
        when(repository.findPhoto(PHOTO)).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> controller.deletePhoto(jwt(OWNER), ALBUM, PHOTO));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
        verify(repository, never()).deletePhoto(anyString());
    }

    @Test
    void thumbnailKeyMirrorsTheLambdaNaming() {
        assertEquals(THUMBNAIL, StorageService.thumbnailKey(OWNER, PHOTO));
    }

    private static PhotoDoc photo(String albumId, String ownerId, String thumbnailKey) {
        return new PhotoDoc(PHOTO, ownerId, albumId, "beach.png", ORIGINAL, thumbnailKey,
                thumbnailKey == null ? GalleryRepository.STATUS_PROCESSING : GalleryRepository.STATUS_READY, 1L);
    }

    private static Jwt jwt(String oid) {
        return Jwt.withTokenValue("token")
                .header("alg", "none")
                .claim("oid", oid)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();
    }
}
