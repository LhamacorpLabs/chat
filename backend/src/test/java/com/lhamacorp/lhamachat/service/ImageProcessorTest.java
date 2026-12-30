package com.lhamacorp.lhamachat.service;

import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.exception.ContentTooLargeException;
import com.lhamacorp.lhamachat.service.image.ImageProcessor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.bind.annotation.ResponseStatus;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImageProcessorTest {

    private final ImageProcessor processor = new ImageProcessor();

    @Test
    void acceptsNormalImage() throws Exception {
        BufferedImage image = new BufferedImage(64, 32, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);

        ImageProcessor.Processed result = processor.process(png(out.toByteArray()));

        assertEquals("image/png", result.contentType());
        BufferedImage stored = decode(result);
        assertEquals(64, stored.getWidth());
        assertEquals(32, stored.getHeight());
    }

    @Test
    void rejectsImageDeclaringHugeDimensions() throws Exception {
        // ~100 bytes on disk, but 50000x50000 pixels (~10 GB) once decoded.
        byte[] bomb = pngWithHeader(50_000, 50_000);
        assertTrue(bomb.length < 200);

        ContentTooLargeException e = assertThrows(ContentTooLargeException.class,
                () -> processor.process(png(bomb)));
        assertTrue(e.getMessage().contains("too large"), e.getMessage());
    }

    @Test
    void rejectsImageOverPixelBudgetWithinSideLimit() throws Exception {
        // Each side is under the limit, but the total pixel count is not.
        assertThrows(ContentTooLargeException.class,
                () -> processor.process(png(pngWithHeader(10_000, 10_000))));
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
        assertThrows(BadRequestException.class, () -> processor.process(png(truncatedPng)));
    }

    @Test
    void rejectsUnsupportedTypeAsBadRequest() {
        MockMultipartFile text = new MockMultipartFile("file", "a.png", "image/png", "hello".getBytes(StandardCharsets.UTF_8));
        assertThrows(BadRequestException.class, () -> processor.process(text));
    }

    // An 80x40 picture, red on the left and blue on the right half, green in the bottom left corner,
    // saved the way a camera held in each of the eight ways would.
    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 6, 7, 8})
    void turnsPhotosUpright(int orientation) throws Exception {
        BufferedImage upright = new BufferedImage(80, 40, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 80; x++) {
            for (int y = 0; y < 40; y++) {
                upright.setRGB(x, y, x < 40 ? (y < 20 ? 0xff0000 : 0x00ff00) : 0x0000ff);
            }
        }
        boolean sideways = orientation >= 5;
        BufferedImage saved = new BufferedImage(sideways ? 40 : 80, sideways ? 80 : 40, BufferedImage.TYPE_INT_RGB);
        for (int column = 0; column < saved.getWidth(); column++) {
            for (int row = 0; row < saved.getHeight(); row++) {
                // The Exif standard says at which side of the picture row 0 and column 0 are.
                int along = sideways ? row : column;
                int down = sideways ? column : row;
                boolean fromRight = orientation == 2 || orientation == 3 || orientation == 6 || orientation == 7;
                boolean fromBottom = orientation == 3 || orientation == 4 || orientation == 7 || orientation == 8;
                saved.setRGB(column, row, upright.getRGB(fromRight ? 79 - along : along, fromBottom ? 39 - down : down));
            }
        }

        BufferedImage result = decode(processor.process(png(jpeg(saved, orientation))));

        assertEquals(80, result.getWidth());
        assertEquals(40, result.getHeight());
        assertColor(0xff0000, result.getRGB(15, 8));
        assertColor(0x00ff00, result.getRGB(15, 32));
        assertColor(0x0000ff, result.getRGB(65, 20));
    }

    @Test
    void shrinksWideAndTallImages() throws Exception {
        BufferedImage wide = decode(processor.process(png(encode(new BufferedImage(3840, 1000, BufferedImage.TYPE_INT_RGB), "png"))));
        assertEquals(1920, wide.getWidth());
        assertEquals(500, wide.getHeight());

        BufferedImage tall = decode(processor.process(png(encode(new BufferedImage(1000, 10_000, BufferedImage.TYPE_INT_RGB), "png"))));
        assertEquals(800, tall.getWidth());
        assertEquals(8000, tall.getHeight());
    }

    @Test
    void rejectsWhatIsTooLargeToStore() throws Exception {
        // Noise doesn't compress. The app never gets here: it can't upload this much.
        BufferedImage noise = new BufferedImage(1920, 3000, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(1);
        for (int x = 0; x < noise.getWidth(); x++) {
            for (int y = 0; y < noise.getHeight(); y++) {
                noise.setRGB(x, y, random.nextInt());
            }
        }
        byte[] png = encode(noise, "png");
        assertThrows(ContentTooLargeException.class, () -> processor.process(png(png)));
    }

    @Test
    void keepsGifsAsTheyAre() throws Exception {
        byte[] gif = encode(new BufferedImage(20, 10, BufferedImage.TYPE_INT_RGB), "gif");

        ImageProcessor.Processed result = processor.process(png(gif));

        assertEquals("image/gif", result.contentType());
        assertArrayEquals(gif, result.content());
    }

    @Test
    void rejectsGifsWithAHugeCanvas() throws Exception {
        byte[] gif = encode(new BufferedImage(20, 10, BufferedImage.TYPE_INT_RGB), "gif");
        gif[7] = (byte) 0xff;
        gif[9] = (byte) 0xff;
        assertThrows(ContentTooLargeException.class, () -> processor.process(png(gif)));
    }

    private static BufferedImage decode(ImageProcessor.Processed image) throws Exception {
        return ImageIO.read(new ByteArrayInputStream(image.content()));
    }

    private static byte[] encode(BufferedImage image, String format) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, format, out));
        return out.toByteArray();
    }

    /** A JPEG with an Exif block that has just the orientation. */
    private static byte[] jpeg(BufferedImage image, int orientation) throws Exception {
        byte[] plain = encode(image, "jpeg");
        ByteBuffer exif = ByteBuffer.allocate(36);
        exif.put((byte) 0xff).put((byte) 0xe1).putShort((short) 34).put("Exif\0\0MM".getBytes(StandardCharsets.US_ASCII));
        exif.putShort((short) 42).putInt(8).putShort((short) 1);
        exif.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientation).putShort((short) 0);
        exif.putInt(0);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(plain, 0, 2);
        out.write(exif.array());
        out.write(plain, 2, plain.length - 2);
        return out.toByteArray();
    }

    private static void assertColor(int expected, int actual) {
        for (int shift = 0; shift <= 16; shift += 8) {
            assertEquals(expected >> shift & 0xff, actual >> shift & 0xff, 40);
        }
    }
}
