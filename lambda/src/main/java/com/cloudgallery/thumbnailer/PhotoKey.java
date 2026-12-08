package com.cloudgallery.thumbnailer;

/** Parses uploads/{ownerId}/{photoId}.{ext} keys written by the API. */
public record PhotoKey(String ownerId, String photoId) {

    public static PhotoKey parse(String key) {
        if (key == null || !key.startsWith("uploads/")) {
            return null;
        }
        String[] parts = key.split("/");
        if (parts.length != 3) {
            return null;
        }
        String file = parts[2];
        int dot = file.lastIndexOf('.');
        if (dot <= 0) {
            return null;
        }
        return new PhotoKey(parts[1], file.substring(0, dot));
    }

    public String thumbnailKey() {
        return "thumbnails/" + ownerId + "/" + photoId + ".jpg";
    }
}
