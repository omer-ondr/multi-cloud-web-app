package com.cloudgallery.thumbnailer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ThumbnailerTest {

    @Test
    void parsesUploadKey() {
        PhotoKey key = PhotoKey.parse("uploads/user-1/photo-1.png");
        assertEquals("user-1", key.ownerId());
        assertEquals("photo-1", key.photoId());
        assertEquals("thumbnails/user-1/photo-1.jpg", key.thumbnailKey());
    }

    @Test
    void ignoresThumbnailKeys() {
        assertNull(PhotoKey.parse("thumbnails/user-1/photo-1.jpg"));
    }

    @Test
    void resizesToMaxSize() throws Exception {
        BufferedImage big = new BufferedImage(1000, 500, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(big, "png", png);

        byte[] thumb = Thumbnails.toJpegThumbnail(png.toByteArray(), 320);
        BufferedImage result = ImageIO.read(new ByteArrayInputStream(thumb));
        assertEquals(320, result.getWidth());
        assertEquals(160, result.getHeight());
    }

    @Test
    void signatureMatchesApiScheme() {
        String sig = Signer.sign("s", "1", "{}");
        assertEquals(64, sig.length());
        assertTrue(sig.matches("[0-9a-f]+"));
    }
}
