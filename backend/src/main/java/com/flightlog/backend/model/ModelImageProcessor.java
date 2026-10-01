package com.flightlog.backend.model;

import com.flightlog.backend.common.web.ApiException;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.stereotype.Component;

@Component
public class ModelImageProcessor {
    public static final long MAX_UPLOAD_BYTES = 5L * 1024 * 1024;
    private static final int MAX_SOURCE_DIMENSION = 4096;
    private static final long MAX_SOURCE_PIXELS = 16_000_000L;
    private static final int MAX_OUTPUT_DIMENSION = 512;
    private static final Set<String> SUPPORTED_FORMATS = Set.of("jpeg", "png");
    private static final String INVALID_IMAGE = "Image must be a valid JPEG or PNG file";

    public byte[] normalize(byte[] source) {
        if (source.length > MAX_UPLOAD_BYTES) {
            throw ApiException.badRequest("Image must not exceed 5 MiB");
        }
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(source))) {
            return encode(fit(decode(input)));
        } catch (ApiException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw ApiException.badRequest(INVALID_IMAGE);
        }
    }

    private BufferedImage decode(ImageInputStream input) throws IOException {
        if (input == null) {
            throw ApiException.badRequest(INVALID_IMAGE);
        }
        ImageReader reader = selectReader(input);
        try {
            reader.setInput(input);
            requireAllowedDimensions(reader.getWidth(0), reader.getHeight(0));
            return reader.read(0);
        } finally {
            reader.dispose();
        }
    }

    private ImageReader selectReader(ImageInputStream input) throws IOException {
        Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
        while (readers.hasNext()) {
            ImageReader reader = readers.next();
            if (SUPPORTED_FORMATS.contains(reader.getFormatName().toLowerCase())) {
                return reader;
            }
            reader.dispose();
        }
        throw ApiException.badRequest(INVALID_IMAGE);
    }

    private void requireAllowedDimensions(int width, int height) {
        if (width > MAX_SOURCE_DIMENSION || height > MAX_SOURCE_DIMENSION) {
            throw ApiException.badRequest("Image dimensions must not exceed 4096 pixels per side");
        }
        if ((long) width * height > MAX_SOURCE_PIXELS) {
            throw ApiException.badRequest("Image must not exceed 16 megapixels");
        }
    }

    private BufferedImage fit(BufferedImage source) {
        int width = source.getWidth();
        int height = source.getHeight();
        if (width <= MAX_OUTPUT_DIMENSION && height <= MAX_OUTPUT_DIMENSION) {
            return source;
        }
        double ratio = Math.min((double) MAX_OUTPUT_DIMENSION / width, (double) MAX_OUTPUT_DIMENSION / height);
        int targetWidth = Math.max(1, (int) Math.round(width * ratio));
        int targetHeight = Math.max(1, (int) Math.round(height * ratio));
        int type = source.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        BufferedImage current = source;
        while (current.getWidth() != targetWidth || current.getHeight() != targetHeight) {
            current = resize(current, Math.max(targetWidth, current.getWidth() / 2),
                    Math.max(targetHeight, current.getHeight() / 2), type);
        }
        return current;
    }

    private BufferedImage resize(BufferedImage source, int width, int height, int type) {
        BufferedImage target = new BufferedImage(width, height, type);
        var graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        return target;
    }

    private byte[] encode(BufferedImage image) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", output)) {
            throw ApiException.badRequest(INVALID_IMAGE);
        }
        return output.toByteArray();
    }
}
