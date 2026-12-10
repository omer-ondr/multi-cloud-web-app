package com.cloudgallery.api.gallery;

import com.cloudgallery.api.gallery.GalleryRepository.AlbumDoc;
import com.cloudgallery.api.gallery.GalleryRepository.PhotoDoc;
import com.cloudgallery.api.gallery.Models.Album;
import com.cloudgallery.api.gallery.Models.CreateAlbumRequest;
import com.cloudgallery.api.gallery.Models.Me;
import com.cloudgallery.api.gallery.Models.Photo;
import com.cloudgallery.api.gallery.Models.UploadUrlRequest;
import com.cloudgallery.api.gallery.Models.UploadUrlResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class GalleryController {

    private final GalleryRepository repository;
    private final StorageService storage;

    public GalleryController(GalleryRepository repository, StorageService storage) {
        this.repository = repository;
        this.storage = storage;
    }

    @GetMapping("/me")
    public Me me(@AuthenticationPrincipal Jwt jwt) {
        return new Me(userId(jwt), jwt.getClaimAsString("name"), jwt.getClaimAsString("preferred_username"));
    }

    @GetMapping("/albums")
    public List<Album> listAlbums(@AuthenticationPrincipal Jwt jwt) {
        return repository.listAlbums(userId(jwt)).stream()
                .map(a -> new Album(a.id(), a.name(), a.createdAt()))
                .toList();
    }

    @PostMapping("/albums")
    @ResponseStatus(HttpStatus.CREATED)
    public Album createAlbum(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateAlbumRequest request) {
        AlbumDoc album = repository.createAlbum(userId(jwt), request.name().trim());
        return new Album(album.id(), album.name(), album.createdAt());
    }

    @GetMapping("/albums/{albumId}/photos")
    public List<Photo> listPhotos(@AuthenticationPrincipal Jwt jwt, @PathVariable String albumId) {
        requireOwnAlbum(jwt, albumId);
        return repository.listPhotos(albumId).stream().map(this::toPhoto).toList();
    }

    @PostMapping("/albums/{albumId}/photos")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadUrlResponse requestUpload(@AuthenticationPrincipal Jwt jwt,
                                           @PathVariable String albumId,
                                           @Valid @RequestBody UploadUrlRequest request) {
        requireOwnAlbum(jwt, albumId);
        if (!StorageService.ALLOWED_TYPES.containsKey(request.contentType())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only JPEG and PNG images are allowed");
        }
        String ownerId = userId(jwt);
        String photoId = UUID.randomUUID().toString();
        String key = StorageService.objectKey(ownerId, photoId, request.contentType());
        repository.createPhoto(photoId, ownerId, albumId, request.fileName(), key);
        return new UploadUrlResponse(photoId, storage.presignUpload(key, request.contentType()), request.contentType());
    }

    /**
     * Removes the original and the thumbnail from S3 (AWS) and the record from Firestore (GCP).
     * Unknown photos, photos of another album and albums of other users all answer 404,
     * so the endpoint does not reveal what exists.
     */
    @DeleteMapping("/albums/{albumId}/photos/{photoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePhoto(@AuthenticationPrincipal Jwt jwt,
                            @PathVariable String albumId,
                            @PathVariable String photoId) {
        requireOwnAlbum(jwt, albumId);
        String ownerId = userId(jwt);
        PhotoDoc photo = repository.findPhoto(photoId)
                .filter(p -> p.albumId().equals(albumId) && p.ownerId().equals(ownerId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found"));
        // The thumbnail key is deterministic, so it is removed even if the Lambda has not reported back yet.
        storage.deleteObjects(List.of(photo.objectKey(), StorageService.thumbnailKey(ownerId, photoId)));
        repository.deletePhoto(photoId);
    }

    private Photo toPhoto(PhotoDoc p) {
        return new Photo(p.id(), p.albumId(), p.fileName(), p.status(), p.createdAt(),
                storage.presignView(p.objectKey()), storage.presignView(p.thumbnailKey()));
    }

    private void requireOwnAlbum(Jwt jwt, String albumId) {
        AlbumDoc album = repository.findAlbum(albumId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Album not found"));
        if (!album.ownerId().equals(userId(jwt))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Album not found");
        }
    }

    /** Entra object id (stable per user and tenant); falls back to sub. */
    static String userId(Jwt jwt) {
        String oid = jwt.getClaimAsString("oid");
        return oid != null ? oid : jwt.getSubject();
    }
}
