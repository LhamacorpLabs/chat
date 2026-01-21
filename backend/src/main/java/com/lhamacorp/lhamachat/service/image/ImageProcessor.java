package com.lhamacorp.lhamachat.service.image;

import org.apache.tika.Tika;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Iterator;
import java.util.Set;

@Component
public class ImageProcessor {

    private final Tika tika = new Tika();
    private static final Set<String> ALLOWED_TYPES = Set.of("image/jpeg", "image/jpg", "image/png", "image/gif");

    public String validateAndProcess(MultipartFile content) {
        validate(content);

        try {
            BufferedImage image = ImageIO.read(content.getInputStream());
            if (image == null) {
                throw new IllegalArgumentException("Invalid image");
            }

            // Scale if too large (e.g., max 1024px width)
            int maxWidth = 1024;
            if (image.getWidth() > maxWidth) {
                double scale = (double) maxWidth / image.getWidth();
                int newHeight = (int) (image.getHeight() * scale);
                BufferedImage scaled = new BufferedImage(maxWidth, newHeight, BufferedImage.TYPE_INT_RGB);
                scaled.getGraphics().drawImage(image, 0, 0, maxWidth, newHeight, null);
                image = scaled;
            }

            // Determine format from filename
            String formatName = getFormatName(content.getOriginalFilename());

            // Compress and write to bytes
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName(formatName);
            if (!writers.hasNext()) {
                throw new IllegalArgumentException("No writer for " + formatName);
            }
            ImageWriter writer = writers.next();
            try (ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
                writer.setOutput(ios);
                ImageWriteParam param = writer.getDefaultWriteParam();
                if (param.canWriteCompressed()) {
                    param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                    param.setCompressionQuality(0.8f);  // 80% quality, adjust 0.5f-0.9f
                }
                writer.write(null, new IIOImage(image, null, null), param);
            } finally {
                writer.dispose();
            }

            return Base64.getEncoder().encodeToString(baos.toByteArray());
        } catch (IOException e) {
            throw new RuntimeException("Image processing failed", e);
        }
    }

    private String getFormatName(String filename) {
        String lower = filename.toLowerCase();
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "jpeg";
        if (lower.endsWith(".png")) return "png";
        if (lower.endsWith(".gif")) return "gif";
        throw new IllegalArgumentException("Unsupported format: " + filename);
    }

    private void validate(MultipartFile content) {
        try {
            String detectedType = tika.detect(content.getInputStream(), content.getOriginalFilename());
            if (!ALLOWED_TYPES.contains(detectedType)) {
                throw new IllegalArgumentException("Invalid content type: " + detectedType);
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Failed to detect content type", e);
        }
    }

}
