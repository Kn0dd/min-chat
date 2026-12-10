package org.example.min.client.ui;

import org.example.min.common.protocol.AvatarData;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Iterator;

final class AvatarImageCropper {
    private static final int[] OUTPUT_SIZES = {256, 192, 128};
    private static final float[] JPEG_QUALITIES = {0.9f, 0.75f, 0.6f, 0.45f, 0.3f};

    private AvatarImageCropper() {
    }

    static String encode(int[] pixels, int width, int height, double x, double y, double selectionSize) {
        if (width < 1 || height < 1 || pixels.length != width * height
                || !Double.isFinite(x) || !Double.isFinite(y)
                || !Double.isFinite(selectionSize) || selectionSize <= 0) {
            throw new IllegalArgumentException("Invalid image crop");
        }

        BufferedImage source = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        source.setRGB(0, 0, width, height, pixels, 0, width);
        int cropSize = Math.max(1, Math.min(Math.min(width, height), (int) Math.round(selectionSize)));
        int cropX = clamp((int) Math.round(x), 0, width - cropSize);
        int cropY = clamp((int) Math.round(y), 0, height - cropSize);

        for (int outputSize : OUTPUT_SIZES) {
            BufferedImage cropped = resizeCrop(source, cropX, cropY, cropSize, outputSize);
            for (float quality : JPEG_QUALITIES) {
                byte[] encoded = writeJpeg(cropped, quality);
                if (encoded.length <= AvatarData.MAX_AVATAR_BYTES) {
                    return AvatarData.normalize(Base64.getEncoder().encodeToString(encoded));
                }
            }
        }
        throw new IllegalArgumentException("Could not compress the selected image");
    }

    private static BufferedImage resizeCrop(BufferedImage source, int x, int y, int size, int outputSize) {
        BufferedImage result = new BufferedImage(outputSize, outputSize, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = result.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, outputSize, outputSize);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(source, 0, 0, outputSize, outputSize,
                    x, y, x + size, y + size, null);
        } finally {
            graphics.dispose();
        }
        return result;
    }

    private static byte[] writeJpeg(BufferedImage image, float quality) {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            throw new IllegalArgumentException("JPEG encoding is not available");
        }
        ImageWriter writer = writers.next();
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             ImageOutputStream output = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(output);
            ImageWriteParam parameters = writer.getDefaultWriteParam();
            parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            parameters.setCompressionQuality(quality);
            writer.write(null, new IIOImage(image, null, null), parameters);
            output.flush();
            return bytes.toByteArray();
        } catch (IOException exception) {
            throw new IllegalArgumentException("Could not encode the selected image", exception);
        } finally {
            writer.dispose();
        }
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(value, maximum));
    }
}