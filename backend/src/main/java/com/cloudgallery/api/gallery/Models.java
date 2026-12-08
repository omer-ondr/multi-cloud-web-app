package com.cloudgallery.api.gallery;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request/response records used by the REST API. */
public final class Models {

    private Models() {}

    public record Album(String id, String name, long createdAt) {}

    public record Photo(
            String id,
            String albumId,
            String fileName,
            String status,
            long createdAt,
            String originalUrl,
            String thumbnailUrl) {}

    public record CreateAlbumRequest(@NotBlank @Size(max = 80) String name) {}

    public record UploadUrlRequest(
            @NotBlank @Size(max = 200) String fileName,
            @NotBlank String contentType) {}

    public record UploadUrlResponse(String photoId, String uploadUrl, String contentType) {}

    public record Me(String id, String name, String email) {}

    /** Body the Lambda sends after it has written the thumbnail. */
    public record ThumbnailReady(String photoId, String key, String thumbnailKey) {}
}
