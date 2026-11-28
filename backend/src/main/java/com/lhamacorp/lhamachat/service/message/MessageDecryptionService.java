package com.lhamacorp.lhamachat.service.message;

import com.lhamacorp.lhamachat.domain.message.Message;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

@Service
public class MessageDecryptionService {

    private final EncryptionService encryptionService;

    public MessageDecryptionService(EncryptionService encryptionService) {
        this.encryptionService = encryptionService;
    }

    @Cacheable(value = "decryptedMessages", key = "#message.id()")
    public String getDecryptedMessage(Message message, String chatId) {
        return encryptionService.decryptMessage(message.message(), chatId);
    }

    public String encryptMessage(String message, String chatId) {
        return encryptionService.encryptMessage(message, chatId);
    }

}