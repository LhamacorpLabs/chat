package com.lhamacorp.lhamachat.service;

import com.lhamacorp.lhamachat.service.message.EncryptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EncryptionServiceTest {

    private EncryptionService encryptionService;

    @BeforeEach
    void setUp() {
        String testMasterKey = "dGVzdC1tYXN0ZXIta2V5LWZvci10ZXN0aW5nLTEyMzQ1Njc4OTA=";
        encryptionService = new EncryptionService(testMasterKey);
    }

    @Test
    void testEncryptDecryptRoundtrip() {
        // given
        String originalMessage = "Hello, World!";
        String chatId = "test-chat-123";

        // when
        String encrypted = encryptionService.encryptMessage(originalMessage, chatId);
        String decrypted = encryptionService.decryptMessage(encrypted, chatId);

        // then
        assertEquals(originalMessage, decrypted);
    }

    @Test
    void testEncryptedMessagesDifferForDifferentChats() {
        // given
        String message = "Same message";
        String chatId1 = "chat-1";
        String chatId2 = "chat-2";

        // when
        String encrypted1 = encryptionService.encryptMessage(message, chatId1);
        String encrypted2 = encryptionService.encryptMessage(message, chatId2);

        // then
        assertNotEquals(encrypted1, encrypted2);
    }

    @Test
    void testSameMessageEncryptsDifferentlyEachTime() {
        // given
        String message = "Test message";
        String chatId = "test-chat";

        // when
        String encrypted1 = encryptionService.encryptMessage(message, chatId);
        String encrypted2 = encryptionService.encryptMessage(message, chatId);

        // then
        assertNotEquals(encrypted1, encrypted2);
        assertEquals(message, encryptionService.decryptMessage(encrypted1, chatId));
        assertEquals(message, encryptionService.decryptMessage(encrypted2, chatId));
    }

    @Test
    void testEncryptionNotNull() {
        // given
        String message = "Test";
        String chatId = "chat";

        // when
        String encrypted = encryptionService.encryptMessage(message, chatId);

        // then
        assertNotNull(encrypted);
        assertFalse(encrypted.isEmpty());
    }

    @Test
    void testDecryptionFailsWithWrongChatId() {
        // given
        String message = "Secret message";
        String correctChatId = "correct-chat";
        String wrongChatId = "wrong-chat";

        String encrypted = encryptionService.encryptMessage(message, correctChatId);

        // when & then
        assertThrows(RuntimeException.class, () -> encryptionService.decryptMessage(encrypted, wrongChatId));
    }

    @Test
    void testRejectsMissingMasterKey() {
        assertThrows(IllegalStateException.class, () -> new EncryptionService(""));
        assertThrows(IllegalStateException.class, () -> new EncryptionService("   "));
        assertThrows(IllegalStateException.class, () -> new EncryptionService(null));
    }

    @Test
    void testRejectsInvalidMasterKey() {
        assertThrows(IllegalStateException.class, () -> new EncryptionService("not base64!"));
    }

    @Test
    void testAcceptsShortMasterKey() {
        // HKDF accepts key material of any length, and existing deployments may use a short key.
        EncryptionService shortKey = new EncryptionService("c2hvcnQ="); // "short", 5 bytes
        String encrypted = shortKey.encryptMessage("hello", "chat-1");
        assertEquals("hello", shortKey.decryptMessage(encrypted, "chat-1"));
    }

    @Test
    void testSameKeyDecryptsAcrossInstances() {
        String key = "dGVzdC1tYXN0ZXIta2V5LWZvci10ZXN0aW5nLTEyMzQ1Njc4OTA=";
        String encrypted = new EncryptionService(key).encryptMessage("persisted", "chat-1");
        assertEquals("persisted", new EncryptionService(key).decryptMessage(encrypted, "chat-1"));
    }
}
