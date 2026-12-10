package com.cloudgallery.api.gallery;

import com.google.api.core.ApiFuture;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import org.springframework.stereotype.Repository;

/**
 * Firestore access. Collections:
 *   albums/{albumId}  { ownerId, name, createdAt }
 *   photos/{photoId}  { ownerId, albumId, fileName, objectKey, thumbnailKey, status, createdAt }
 */
@Repository
public class GalleryRepository {

    public static final String STATUS_PROCESSING = "PROCESSING";
    public static final String STATUS_READY = "READY";

    private final Firestore db;

    public GalleryRepository(Firestore db) {
        this.db = db;
    }

    public record AlbumDoc(String id, String ownerId, String name, long createdAt) {}

    public record PhotoDoc(String id, String ownerId, String albumId, String fileName,
                           String objectKey, String thumbnailKey, String status, long createdAt) {}

    public AlbumDoc createAlbum(String ownerId, String name) {
        DocumentReference ref = db.collection("albums").document();
        long now = System.currentTimeMillis();
        Map<String, Object> data = new HashMap<>();
        data.put("ownerId", ownerId);
        data.put("name", name);
        data.put("createdAt", now);
        await(ref.set(data));
        return new AlbumDoc(ref.getId(), ownerId, name, now);
    }

    public List<AlbumDoc> listAlbums(String ownerId) {
        List<QueryDocumentSnapshot> docs = await(
                db.collection("albums").whereEqualTo("ownerId", ownerId).get()).getDocuments();
        // Sorted in memory so no composite index is needed.
        return docs.stream()
                .map(GalleryRepository::toAlbum)
                .sorted(Comparator.comparingLong(AlbumDoc::createdAt).reversed())
                .toList();
    }

    public Optional<AlbumDoc> findAlbum(String albumId) {
        DocumentSnapshot doc = await(db.collection("albums").document(albumId).get());
        return doc.exists() ? Optional.of(toAlbum(doc)) : Optional.empty();
    }

    public PhotoDoc createPhoto(String photoId, String ownerId, String albumId,
                                String fileName, String objectKey) {
        long now = System.currentTimeMillis();
        Map<String, Object> data = new HashMap<>();
        data.put("ownerId", ownerId);
        data.put("albumId", albumId);
        data.put("fileName", fileName);
        data.put("objectKey", objectKey);
        data.put("thumbnailKey", null);
        data.put("status", STATUS_PROCESSING);
        data.put("createdAt", now);
        await(db.collection("photos").document(photoId).set(data));
        return new PhotoDoc(photoId, ownerId, albumId, fileName, objectKey, null, STATUS_PROCESSING, now);
    }

    public List<PhotoDoc> listPhotos(String albumId) {
        List<QueryDocumentSnapshot> docs = await(
                db.collection("photos").whereEqualTo("albumId", albumId).get()).getDocuments();
        return docs.stream()
                .map(GalleryRepository::toPhoto)
                .sorted(Comparator.comparingLong(PhotoDoc::createdAt).reversed())
                .toList();
    }

    public Optional<PhotoDoc> findPhoto(String photoId) {
        DocumentSnapshot doc = await(db.collection("photos").document(photoId).get());
        return doc.exists() ? Optional.of(toPhoto(doc)) : Optional.empty();
    }

    public void deletePhoto(String photoId) {
        await(db.collection("photos").document(photoId).delete());
    }

    public void markThumbnailReady(String photoId, String thumbnailKey) {
        Map<String, Object> update = new HashMap<>();
        update.put("thumbnailKey", thumbnailKey);
        update.put("status", STATUS_READY);
        await(db.collection("photos").document(photoId).update(update));
    }

    private static AlbumDoc toAlbum(DocumentSnapshot d) {
        return new AlbumDoc(d.getId(), d.getString("ownerId"), d.getString("name"), longValue(d, "createdAt"));
    }

    private static PhotoDoc toPhoto(DocumentSnapshot d) {
        return new PhotoDoc(d.getId(), d.getString("ownerId"), d.getString("albumId"),
                d.getString("fileName"), d.getString("objectKey"), d.getString("thumbnailKey"),
                d.getString("status"), longValue(d, "createdAt"));
    }

    private static long longValue(DocumentSnapshot d, String field) {
        Long value = d.getLong(field);
        return value == null ? 0L : value;
    }

    private static <T> T await(ApiFuture<T> future) {
        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while calling Firestore", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Firestore call failed", e.getCause());
        }
    }
}
