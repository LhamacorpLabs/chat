package com.lhamacorp.lhamachat.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Service for encrypting/decrypting chat messages using HKDF key derivation.
 * Each chat gets a unique key derived from masterKey + chatId using HKDF-SHA256.
 */
@Service
@Slf4j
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

    public EncryptionService(@Value("${chat.encryption.master-key:}") String masterKeyBase64) {
        this.secureRandom = new SecureRandom();
        this.masterKey = initializeMasterKey(masterKeyBase64);
    }

    /**
     * Encrypt a message using HKDF key derivation from masterKey + chatId
     */
    public String encryptMessage(String message, String chatId) {
        try {
            // Derive chat-specific key using HKDF
            SecretKey chatKey = deriveChatKey(chatId);

            // Generate random IV for this message
            byte[] iv = new byte[GCM_IV_LENGTH];
            secureRandom.nextBytes(iv);

            // Setup cipher for encryption
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            GCMParameterSpec parameterSpec = new GCMParameterSpec(GCM_TAG_LENGTH * 8, iv);
            cipher.init(Cipher.ENCRYPT_MODE, chatKey, parameterSpec);

            // Encrypt the message
            byte[] encryptedBytes = cipher.doFinal(message.getBytes(StandardCharsets.UTF_8));

            // Combine IV + encrypted data and encode as Base64
            byte[] encryptedWithIv = new byte[GCM_IV_LENGTH + encryptedBytes.length];
            System.arraycopy(iv, 0, encryptedWithIv, 0, GCM_IV_LENGTH);
            System.arraycopy(encryptedBytes, 0, encryptedWithIv, GCM_IV_LENGTH, encryptedBytes.length);

            return Base64.getEncoder().encodeToString(encryptedWithIv);
        } catch (Exception e) {
            log.error("Failed to encrypt message for chat {}", chatId, e);
            throw new RuntimeException("Failed to encrypt message", e);
        }
    }

    /**
     * Decrypt a message using HKDF key derivation from masterKey + chatId
     */
    public String decryptMessage(String encryptedMessage, String chatId) {
        try {
            // Derive chat-specific key using HKDF
            SecretKey chatKey = deriveChatKey(chatId);

            // Decode the Base64 encrypted data
            byte[] encryptedWithIv = Base64.getDecoder().decode(encryptedMessage);

            // Extract IV and encrypted data
            byte[] iv = new byte[GCM_IV_LENGTH];
            byte[] encryptedBytes = new byte[encryptedWithIv.length - GCM_IV_LENGTH];
            System.arraycopy(encryptedWithIv, 0, iv, 0, GCM_IV_LENGTH);
            System.arraycopy(encryptedWithIv, GCM_IV_LENGTH, encryptedBytes, 0, encryptedBytes.length);

            // Setup cipher for decryption
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            GCMParameterSpec parameterSpec = new GCMParameterSpec(GCM_TAG_LENGTH * 8, iv);
            cipher.init(Cipher.DECRYPT_MODE, chatKey, parameterSpec);

            // Decrypt the message
            byte[] decryptedBytes = cipher.doFinal(encryptedBytes);
            return new String(decryptedBytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.error("Failed to decrypt message for chat {}", chatId, e);
            throw new RuntimeException("Failed to decrypt message", e);
        }
    }

    /**
     * Derive a chat-specific encryption key using HKDF-SHA256
     * Implementation of RFC 5869 HKDF using HMAC-SHA256
     */
    private SecretKey deriveChatKey(String chatId) {
        try {
            // Step 1: Extract - use chatId as salt, masterKey as input key material
            byte[] salt = chatId.getBytes(StandardCharsets.UTF_8);
            byte[] ikm = masterKey.getEncoded();
            byte[] prk = hkdfExtract(salt, ikm);

            // Step 2: Expand - generate the final key using HKDF info
            byte[] info = HKDF_INFO.getBytes(StandardCharsets.UTF_8);
            byte[] chatKeyBytes = hkdfExpand(prk, info, KEY_LENGTH_BYTES);

            return new SecretKeySpec(chatKeyBytes, ALGORITHM);
        } catch (Exception e) {
            log.error("Failed to derive chat key for chat {}", chatId, e);
            throw new RuntimeException("Failed to derive chat encryption key", e);
        }
    }

    /**
     * HKDF Extract step: PRK = HMAC-Hash(salt, IKM)
     */
    private byte[] hkdfExtract(byte[] salt, byte[] ikm) throws NoSuchAlgorithmException, InvalidKeyException {
        Mac hmac = Mac.getInstance(HKDF_ALGORITHM);

        // If salt is empty or null, use a string of zeros
        if (salt == null || salt.length == 0) {
            salt = new byte[hmac.getMacLength()];
        }

        SecretKeySpec saltKey = new SecretKeySpec(salt, HKDF_ALGORITHM);
        hmac.init(saltKey);
        return hmac.doFinal(ikm);
    }

    /**
     * HKDF Expand step: OKM = HMAC-Hash(PRK, info | counter)
     */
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

    /**
     * Initialize master key from environment variable or generate a new one
     */
    private SecretKey initializeMasterKey(String masterKeyBase64) {
        try {
            if (masterKeyBase64 == null || masterKeyBase64.trim().isEmpty()) {
                log.warn("No master key provided in chat_master_key environment variable. " +
                        "Generating a temporary key. This should not be used in production!");

                KeyGenerator keyGenerator = KeyGenerator.getInstance(ALGORITHM);
                keyGenerator.init(KEY_LENGTH);
                SecretKey tempKey = keyGenerator.generateKey();

                log.warn("Generated temporary master key (Base64): {}",
                        Base64.getEncoder().encodeToString(tempKey.getEncoded()));
                log.warn("Set this key in chat_master_key environment variable for production use");

                return tempKey;
            } else {
                byte[] keyBytes = Base64.getDecoder().decode(masterKeyBase64);
                return new SecretKeySpec(keyBytes, ALGORITHM);
            }
        } catch (Exception e) {
            log.error("Failed to initialize master key", e);
            throw new RuntimeException("Failed to initialize encryption master key", e);
        }
    }
}