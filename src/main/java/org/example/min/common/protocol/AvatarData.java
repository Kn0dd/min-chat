package org.example.min.common.protocol;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Iterator;
import java.util.Locale;

public final class AvatarData {
    public static final int MAX_AVATAR_BYTES = 256 * 1024;
    private static final int MAX_IMAGE_DIMENSION = 512;
    private static final int MAX_ENCODED_LENGTH = ((MAX_AVATAR_BYTES + 2) / 3) * 4;

    private AvatarData() {
    }

    public static String normalize(String avatar) {
        if (avatar == null || avatar.isBlank()) {
            return null;
        }
        if (avatar.length() > MAX_ENCODED_LENGTH) {
            throw new IllegalArgumentException("Avatar must be no larger than 256 KB");
        }

        byte[] imageBytes;
        try {
            imageBytes = Base64.getDecoder().decode(avatar);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Avatar must be a PNG or JPEG image", exception);
        }
        if (imageBytes.length == 0 || imageBytes.length > MAX_AVATAR_BYTES || !isSupportedImage(imageBytes)) {
            throw new IllegalArgumentException("Avatar must be a PNG or JPEG image no larger than 256 KB"
                    + " and 512 × 512 pixels");
        }
        return Base64.getEncoder().encodeToString(imageBytes);
    }

    private static boolean isSupportedImage(byte[] imageBytes) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(imageBytes))) {
            if (input == null) {
                return false;
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return false;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (!(format.equals("png") || format.equals("jpeg") || format.equals("jpg"))
                        || width < 1 || height < 1
                        || width > MAX_IMAGE_DIMENSION || height > MAX_IMAGE_DIMENSION) {
                    return false;
                }
                return reader.read(0) != null;
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            return false;
        }
    }
}