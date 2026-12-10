package org.example.min.common.protocol;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AvatarDataTest {
    @Test
    void acceptsValidPngImage() throws Exception {
        String encodedImage = Base64.getEncoder().encodeToString(pngImage(32, 32));

        assertEquals(encodedImage, AvatarData.normalize(encodedImage));
    }

    @Test
    void allowsMissingAvatar() {
        assertNull(AvatarData.normalize(null));
        assertNull(AvatarData.normalize(""));
    }

    @Test
    void rejectsNonImageData() {
        String encodedData = Base64.getEncoder().encodeToString(new byte[]{1, 2, 3});

        assertThrows(IllegalArgumentException.class, () -> AvatarData.normalize(encodedData));
    }

    @Test
    void rejectsOversizedAndOverdimensionedImages() throws Exception {
        String oversizedImage = Base64.getEncoder().encodeToString(new byte[AvatarData.MAX_AVATAR_BYTES + 1]);
        String overdimensionedImage = Base64.getEncoder().encodeToString(pngImage(513, 1));

        assertThrows(IllegalArgumentException.class, () -> AvatarData.normalize(oversizedImage));
        assertThrows(IllegalArgumentException.class, () -> AvatarData.normalize(overdimensionedImage));
    }

    private static byte[] pngImage(int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }
}