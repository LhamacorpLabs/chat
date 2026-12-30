package com.lhamacorp.lhamachat.service.image;

import com.drew.imaging.ImageMetadataReader;
import com.drew.imaging.ImageProcessingException;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.exception.ContentTooLargeException;
import org.apache.tika.Tika;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Transparency;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Set;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

@Component
public class ImageProcessor {

    private final Tika tika = new Tika();
    private static final Set<String> ALLOWED_TYPES = Set.of("image/jpeg", "image/png", "image/gif");
    private static final int MAX_WIDTH = 1920;
    // High enough to keep long screenshots readable.
    private static final int MAX_HEIGHT = 8000;
    // Checked before decoding, to reject decompression bombs.
    private static final int MAX_SIDE = 12_000;
    private static final long MAX_PIXELS = 40_000_000L;
    // MongoDB can't store documents over 16 MB.
    private static final int MAX_STORED_BYTES = 10 * 1024 * 1024;

    public record Processed(byte[] content, String contentType) {
    }

    /** Turns photos upright and shrinks what is too large. GIFs are kept as they are, so that they stay animated. */
    public Processed process(MultipartFile file) {
        try {
            byte[] original = file.getBytes();
            String type = tika.detect(original);
            if (!ALLOWED_TYPES.contains(type)) {
                throw new BadRequestException("Unsupported file type: " + type);
            }
            checkDimensions(original);

            BufferedImage image = ImageIO.read(new ByteArrayInputStream(original));
            if (image == null) {
                throw new BadRequestException("Invalid image data");
            }
            if (type.equals("image/gif")) {
                checkGifCanvas(original);
                return new Processed(original, type);
            }

            int orientation = type.equals("image/jpeg") ? orientation(original) : 1;
            byte[] content = compress(uprightAndScaled(image, orientation), type.split("/")[1]);
            if (content.length > MAX_STORED_BYTES) {
                throw new ContentTooLargeException("Image too large");
            }
            return new Processed(content, type);
        } catch (IOException e) {
            throw new BadRequestException("Invalid image data", e);
        }
    }

    /** How the camera was held, as an Exif orientation from 1 (upright) to 8. */
    private static int orientation(byte[] jpeg) {
        try {
            ExifIFD0Directory exif = ImageMetadataReader.readMetadata(new ByteArrayInputStream(jpeg))
                    .getFirstDirectoryOfType(ExifIFD0Directory.class);
            Integer orientation = exif == null ? null : exif.getInteger(ExifIFD0Directory.TAG_ORIENTATION);
            return orientation == null || orientation < 1 || orientation > 8 ? 1 : orientation;
        } catch (ImageProcessingException | IOException e) {
            return 1;
        }
    }

    private static BufferedImage uprightAndScaled(BufferedImage source, int orientation) {
        int sourceWidth = source.getWidth();
        int sourceHeight = source.getHeight();
        boolean sideways = orientation >= 5;
        int width = sideways ? sourceHeight : sourceWidth;
        int height = sideways ? sourceWidth : sourceHeight;
        double scale = Math.min(1, Math.min((double) MAX_WIDTH / width, (double) MAX_HEIGHT / height));
        if (scale == 1 && orientation == 1) {
            return source;
        }

        // Where x and y of the source end up: x' = a*x + c*y + e, y' = b*x + d*y + f.
        AffineTransform upright = switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, width, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, width, height);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, height);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, width, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, width, height);
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, height);
            default -> new AffineTransform();
        };
        int targetWidth = Math.max(1, (int) Math.round(width * scale));
        int targetHeight = Math.max(1, (int) Math.round(height * scale));
        upright.preConcatenate(AffineTransform.getScaleInstance((double) targetWidth / width, (double) targetHeight / height));

        int type = source.getTransparency() == Transparency.OPAQUE ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB;
        BufferedImage result = new BufferedImage(targetWidth, targetHeight, type);
        Graphics2D graphics = result.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(source, upright, null);
        } finally {
            graphics.dispose();
        }
        return result;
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

    private static void checkDimensions(byte[] content) throws IOException {
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            Iterator<ImageReader> readers = iis == null ? null : ImageIO.getImageReaders(iis);
            if (readers == null || !readers.hasNext()) {
                throw new BadRequestException("Invalid image data");
            }

            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                checkDimensions(reader.getWidth(0), reader.getHeight(0));
            } finally {
                reader.dispose();
            }
        }
    }

    // The canvas can be larger than its first frame, which is all that ImageIO looks at.
    private static void checkGifCanvas(byte[] gif) {
        checkDimensions(Byte.toUnsignedInt(gif[6]) | Byte.toUnsignedInt(gif[7]) << 8,
                Byte.toUnsignedInt(gif[8]) | Byte.toUnsignedInt(gif[9]) << 8);
    }

    private static void checkDimensions(long width, long height) {
        if (width <= 0 || height <= 0) {
            throw new BadRequestException("Invalid image data");
        }
        if (width > MAX_SIDE || height > MAX_SIDE || width * height > MAX_PIXELS) {
            throw new ContentTooLargeException("Image dimensions too large: " + width + "x" + height);
        }
    }
}
