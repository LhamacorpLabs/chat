package com.lhamacorp.lhamachat.service.image;

import com.lhamacorp.lhamachat.service.message.EncryptionService;
import org.springframework.stereotype.Component;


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

    public byte[] encrypt(byte[] content, String imageId) {
        return encryptionService.encrypt(content, CONTEXT_PREFIX + imageId);
    }

    public byte[] decrypt(byte[] content, String imageId) {
        return encryptionService.decrypt(content, CONTEXT_PREFIX + imageId);
    }

}
