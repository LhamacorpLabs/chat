package com.lhamacorp.lhamachat.service;

import com.lhamacorp.lhamachat.domain.message.Message;
import com.lhamacorp.lhamachat.service.message.EncryptionService;
import com.lhamacorp.lhamachat.service.message.MessageDecryptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MessageDecryptionServiceTest {

    @Mock
    private EncryptionService encryptionService;

    private MessageDecryptionService messageDecryptionService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        messageDecryptionService = new MessageDecryptionService(encryptionService);
    }

    @Test
    void testGetDecryptedMessage() {
        // given
        String messageId = "msg-123";
        String chatId = "chat-456";
        String encryptedMessage = "encrypted-content";
        String decryptedMessage = "decrypted-content";

        Message message = new Message(messageId, chatId, 1, "user-1", encryptedMessage, null, Instant.now());
        when(encryptionService.decryptMessage(encryptedMessage, chatId)).thenReturn(decryptedMessage);

        // when
        String result = messageDecryptionService.getDecryptedMessage(message);

        // then
        assertEquals(decryptedMessage, result);
        verify(encryptionService).decryptMessage(encryptedMessage, chatId);
    }

    @Test
    void testEncryptMessage() {
        // given
        String plainMessage = "Hello World";
        String chatId = "chat-123";
        String encryptedMessage = "encrypted-result";

        when(encryptionService.encryptMessage(plainMessage, chatId)).thenReturn(encryptedMessage);

        // when
        String result = messageDecryptionService.encryptMessage(plainMessage, chatId);

        // then
        assertEquals(encryptedMessage, result);
        verify(encryptionService).encryptMessage(plainMessage, chatId);
    }
}