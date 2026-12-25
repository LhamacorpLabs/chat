package com.lhamacorp.lhamachat.service.message;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

// AES-GCM with a per-chat key derived from the master key and chat id (HKDF-SHA256, RFC 5869).
// Stored format: Base64(IV || ciphertext+tag).
@Service
public class EncryptionService {

    private static final String ALGORITHM = "AES";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String HKDF_ALGORITHM = "HmacSHA256";
    private static final int KEY_LENGTH = 256;
    private static final int KEY_LENGTH_BYTES = 32;
    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_LENGTH = 16;
    private static final String HKDF_INFO = "lhama-chat-encryption";

    private final SecretKey masterKey;
    private final SecureRandom secureRandom;
    private final boolean keyConfigured;

    public EncryptionService(@Value("${chat.encryption.master-key:}") String masterKeyBase64) {
        this.secureRandom = new SecureRandom();
        this.masterKey = initializeMasterKey(masterKeyBase64);
        this.keyConfigured = masterKeyBase64 != null && !masterKeyBase64.trim().isEmpty();
    }

    public String encryptMessage(String message, String chatId) {
        return Base64.getEncoder().encodeToString(encrypt(message.getBytes(StandardCharsets.UTF_8), chatId));
    }

    public String decryptMessage(String encryptedMessage, String chatId) {
        return new String(decrypt(Base64.getDecoder().decode(encryptedMessage), chatId), StandardCharsets.UTF_8);
    }

    /** Returns IV || ciphertext+tag, with a key derived from {@code context} (a chat id for messages). */
    public byte[] encrypt(byte[] plain, String context) {
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, deriveChatKey(context), new GCMParameterSpec(GCM_TAG_LENGTH * 8, iv));
            byte[] encrypted = cipher.doFinal(plain);

            return ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array();
        } catch (Exception e) {
            throw new RuntimeException("Failed to encrypt", e);
        }
    }

    public byte[] decrypt(byte[] ivAndEncrypted, String context) {
        try {
            byte[] iv = Arrays.copyOfRange(ivAndEncrypted, 0, GCM_IV_LENGTH);
            byte[] encrypted = Arrays.copyOfRange(ivAndEncrypted, GCM_IV_LENGTH, ivAndEncrypted.length);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, deriveChatKey(context), new GCMParameterSpec(GCM_TAG_LENGTH * 8, iv));
            return cipher.doFinal(encrypted);
        } catch (Exception e) {
            throw new RuntimeException("Failed to decrypt", e);
        }
    }

    public boolean isKeyConfigured() {
        return keyConfigured;
    }

    private SecretKey deriveChatKey(String chatId) {
        try {
            byte[] prk = hkdfExtract(chatId.getBytes(StandardCharsets.UTF_8), masterKey.getEncoded());
            byte[] chatKey = hkdfExpand(prk, HKDF_INFO.getBytes(StandardCharsets.UTF_8), KEY_LENGTH_BYTES);
            return new SecretKeySpec(chatKey, ALGORITHM);
        } catch (Exception e) {
            throw new RuntimeException("Failed to derive chat encryption key", e);
        }
    }

    // PRK = HMAC-Hash(salt, IKM)
    private byte[] hkdfExtract(byte[] salt, byte[] ikm) throws NoSuchAlgorithmException, InvalidKeyException {
        Mac hmac = Mac.getInstance(HKDF_ALGORITHM);
        if (salt == null || salt.length == 0) {
            salt = new byte[hmac.getMacLength()];
        }

        SecretKeySpec saltKey = new SecretKeySpec(salt, HKDF_ALGORITHM);
        hmac.init(saltKey);
        return hmac.doFinal(ikm);
    }

    // OKM = T(1) | T(2) | ..., T(i) = HMAC-Hash(PRK, T(i-1) | info | i)
    private byte[] hkdfExpand(byte[] prk, byte[] info, int length) throws NoSuchAlgorithmException, InvalidKeyException {
        Mac hmac = Mac.getInstance(HKDF_ALGORITHM);
        SecretKeySpec prkKey = new SecretKeySpec(prk, HKDF_ALGORITHM);
        hmac.init(prkKey);

        int hashLength = hmac.getMacLength();
        int n = (int) Math.ceil((double) length / hashLength);

        if (n > 255) {
            throw new IllegalArgumentException("HKDF: output length too large");
        }

        byte[] okm = new byte[length];
        byte[] t = new byte[0];

        for (int i = 1; i <= n; i++) {
            hmac.reset();
            hmac.update(t);
            if (info != null) {
                hmac.update(info);
            }
            hmac.update((byte) i);
            t = hmac.doFinal();

            int copyLength = Math.min(t.length, length - (i - 1) * hashLength);
            System.arraycopy(t, 0, okm, (i - 1) * hashLength, copyLength);
        }

        return okm;
    }

    // Without a configured key, a random one is generated: messages won't survive a restart.
    private SecretKey initializeMasterKey(String masterKeyBase64) {
        try {
            if (masterKeyBase64 == null || masterKeyBase64.trim().isEmpty()) {
                KeyGenerator keyGenerator = KeyGenerator.getInstance(ALGORITHM);
                keyGenerator.init(KEY_LENGTH);
                return keyGenerator.generateKey();
            } else {
                byte[] keyBytes = Base64.getDecoder().decode(masterKeyBase64);
                return new SecretKeySpec(keyBytes, ALGORITHM);
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize encryption master key", e);
        }
    }
}