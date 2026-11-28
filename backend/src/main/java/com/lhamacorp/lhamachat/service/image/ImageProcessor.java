package com.lhamacorp.lhamachat.service.image;

import com.lhamacorp.lhamachat.exception.ContentTooLargeException;
import org.apache.tika.Tika;
import org.apache.tika.io.TikaInputStream;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Base64;
import java.util.Iterator;
import java.util.Set;

@Component
public class ImageProcessor {

    private final Tika tika = new Tika();
    private static final Set<String> ALLOWED_TYPES = Set.of("image/jpeg", "image/png", "image/gif");
    private static final int MAX_WIDTH = 1920;
    // Checked from the header before decoding: a small file can declare dimensions that
    // need gigabytes of memory once decoded (decompression bomb).
    private static final int MAX_SIDE = 12_000;
    private static final long MAX_PIXELS = 40_000_000L;

    public String validateAndProcess(MultipartFile file) {
        String mimeType = validate(file);
        checkDimensions(file);

        BufferedImage sourceImage = null;
        BufferedImage processedImage = null;

        try {
            sourceImage = ImageIO.read(file.getInputStream());
            if (sourceImage == null) {
                throw new IllegalArgumentException("Invalid image data");
            }

            processedImage = scaleIfNeeded(sourceImage);
            String formatName = mimeType.split("/")[1];
            byte[] imageBytes = compress(processedImage, formatName);

            return Base64.getEncoder().encodeToString(imageBytes);
        } catch (IOException e) {
            throw new RuntimeException("Image processing failed", e);
        } finally {
            if (processedImage != null && processedImage != sourceImage) {
                processedImage.flush();
            }
            if (sourceImage != null) {
                sourceImage.flush();
            }
        }
    }

    private BufferedImage scaleIfNeeded(BufferedImage source) {
        if (source.getWidth() <= MAX_WIDTH) {
            return source;
        }

        double ratio = (double) MAX_WIDTH / source.getWidth();
        int targetHeight = (int) (source.getHeight() * ratio);

        int type = source.getTransparency() == Transparency.OPAQUE ?
                BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB;

        BufferedImage scaled = new BufferedImage(MAX_WIDTH, targetHeight, type);
        Graphics2D g2d = scaled.createGraphics();
        try {
            g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2d.drawImage(source, 0, 0, MAX_WIDTH, targetHeight, null);
        } finally {
            g2d.dispose();
        }
        return scaled;
    }

    private byte[] compress(BufferedImage image, String formatName) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();

        if ("jpeg".equalsIgnoreCase(formatName) || "jpg".equalsIgnoreCase(formatName)) {
            Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
            if (writers.hasNext()) {
                ImageWriter writer = writers.next();
                try (ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
                    writer.setOutput(ios);
                    ImageWriteParam param = writer.getDefaultWriteParam();
                    if (param.canWriteCompressed()) {
                        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                        param.setCompressionQuality(0.8f);
                    }
                    writer.write(null, new IIOImage(image, null, null), param);
                    return baos.toByteArray();
                } finally {
                    writer.dispose();
                }
            }
        }

        ImageIO.write(image, formatName, baos);
        return baos.toByteArray();
    }

    private String validate(MultipartFile file) {
        try (InputStream is = file.getInputStream();
             TikaInputStream tis = TikaInputStream.get(is)) {
            String detectedType = tika.detect(tis);
            if (!ALLOWED_TYPES.contains(detectedType)) {
                throw new IllegalArgumentException("Unsupported file type: " + detectedType);
            }
            return detectedType;
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not verify file type", e);
        }
    }

    private void checkDimensions(MultipartFile file) {
        try (InputStream is = file.getInputStream();
             ImageInputStream iis = ImageIO.createImageInputStream(is)) {
            Iterator<ImageReader> readers = iis == null ? null : ImageIO.getImageReaders(iis);
            if (readers == null || !readers.hasNext()) {
                throw new IllegalArgumentException("Invalid image data");
            }

            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                long width = reader.getWidth(0);
                long height = reader.getHeight(0);
                if (width <= 0 || height <= 0) {
                    throw new IllegalArgumentException("Invalid image data");
                }
                if (width > MAX_SIDE || height > MAX_SIDE || width * height > MAX_PIXELS) {
                    // 413, which the chat page shows as "image too large".
                    throw new ContentTooLargeException("Image dimensions too large: " + width + "x" + height);
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not read image dimensions", e);
        }
    }
}
