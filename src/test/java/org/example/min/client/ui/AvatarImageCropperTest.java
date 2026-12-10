package org.example.min.client.ui;

import org.example.min.common.protocol.AvatarData;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AvatarImageCropperTest {
    @Test
    void cropsHighResolutionImageToProtocolLimits() throws Exception {
        int width = 1200;
        int height = 900;
        int[] pixels = new int[width * height];
        BufferedImage source = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                source.setRGB(x, y, x < 600 ? Color.RED.getRGB() : Color.BLUE.getRGB());
            }
        }
        source.getRGB(0, 0, width, height, pixels, 0, width);

        String encoded = AvatarImageCropper.encode(pixels, width, height, 600, 0, 600);
        byte[] imageBytes = Base64.getDecoder().decode(AvatarData.normalize(encoded));
        BufferedImage cropped = ImageIO.read(new ByteArrayInputStream(imageBytes));

        assertEquals(256, cropped.getWidth());
        assertEquals(256, cropped.getHeight());
        assertTrue(imageBytes.length <= AvatarData.MAX_AVATAR_BYTES);
        Color center = new Color(cropped.getRGB(128, 128));
        assertTrue(center.getBlue() > center.getRed());
    }
}