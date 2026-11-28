package com.lhamacorp.lhamachat.service;

import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.exception.ContentTooLargeException;
import com.lhamacorp.lhamachat.service.image.ImageProcessor;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.bind.annotation.ResponseStatus;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImageProcessorTest {

    private final ImageProcessor processor = new ImageProcessor();

    @Test
    void acceptsNormalImage() throws Exception {
        BufferedImage image = new BufferedImage(64, 32, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);

        String result = processor.validateAndProcess(png(out.toByteArray()));

        assertFalse(result.isBlank());
    }

    @Test
    void rejectsImageDeclaringHugeDimensions() throws Exception {
        // ~100 bytes on disk, but 50000x50000 pixels (~10 GB) once decoded.
        byte[] bomb = pngWithHeader(50_000, 50_000);
        assertTrue(bomb.length < 200);

        ContentTooLargeException e = assertThrows(ContentTooLargeException.class,
                () -> processor.validateAndProcess(png(bomb)));
        assertTrue(e.getMessage().contains("too large"), e.getMessage());
    }

    @Test
    void rejectsImageOverPixelBudgetWithinSideLimit() throws Exception {
        // Each side is under the limit, but the total pixel count is not.
        assertThrows(ContentTooLargeException.class,
                () -> processor.validateAndProcess(png(pngWithHeader(10_000, 10_000))));
    }

    @Test
    void tooLargeImagesAreReportedAs413() {
        ResponseStatus status = ContentTooLargeException.class.getAnnotation(ResponseStatus.class);
        assertEquals(HttpStatus.CONTENT_TOO_LARGE, status.value());
    }

    private static MockMultipartFile png(byte[] bytes) {
        return new MockMultipartFile("file", "image.png", "image/png", bytes);
    }

    /** A valid PNG signature and IHDR declaring the given size, with one tiny IDAT chunk. */
    private static byte[] pngWithHeader(int width, int height) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'});

        ByteBuffer ihdr = ByteBuffer.allocate(13);
        ihdr.putInt(width).putInt(height).put((byte) 8).put((byte) 2).put((byte) 0).put((byte) 0).put((byte) 0);
        chunk(out, "IHDR", ihdr.array());

        Deflater deflater = new Deflater();
        deflater.setInput(new byte[16]);
        deflater.finish();
        byte[] compressed = new byte[64];
        int length = deflater.deflate(compressed);
        byte[] idat = new byte[length];
        System.arraycopy(compressed, 0, idat, 0, length);
        chunk(out, "IDAT", idat);

        chunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[] data) throws Exception {
        byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        out.write(ByteBuffer.allocate(4).putInt(data.length).array());
        out.write(typeBytes);
        out.write(data);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        out.write(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }

    @Test
    void rejectsCorruptImageAsBadRequest() {
        byte[] truncatedPng = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 13};
        assertThrows(BadRequestException.class, () -> processor.validateAndProcess(png(truncatedPng)));
    }

    @Test
    void rejectsUnsupportedTypeAsBadRequest() {
        MockMultipartFile text = new MockMultipartFile("file", "a.png", "image/png", "hello".getBytes(StandardCharsets.UTF_8));
        assertThrows(BadRequestException.class, () -> processor.validateAndProcess(text));
    }
}
