package com.lhamacorp.lhamachat.service.image;

import com.lhamacorp.lhamachat.service.message.EncryptionService;
import org.springframework.stereotype.Component;

import java.util.Base64;

/**
 * Encrypts image content with a key derived from the image id, as the chat isn't known at upload.
 * Without a configured master key images are stored as they are: the generated key is lost on
 * restart, and the images would be lost with it.
 */
@Component
public class ImageCipher {

    private static final String CONTEXT_PREFIX = "image:";

    private final EncryptionService encryptionService;

    public ImageCipher(EncryptionService encryptionService) {
        this.encryptionService = encryptionService;
    }

    public boolean isEnabled() {
        return encryptionService.isKeyConfigured();
    }

    /** Takes and returns Base64; the encryption works on the raw bytes, so the size barely grows. */
    public String encrypt(String base64Content, String imageId) {
        byte[] encrypted = encryptionService.encrypt(Base64.getDecoder().decode(base64Content), CONTEXT_PREFIX + imageId);
        return Base64.getEncoder().encodeToString(encrypted);
    }

    public String decrypt(String storedContent, String imageId) {
        byte[] decrypted = encryptionService.decrypt(Base64.getDecoder().decode(storedContent), CONTEXT_PREFIX + imageId);
        return Base64.getEncoder().encodeToString(decrypted);
    }

}
