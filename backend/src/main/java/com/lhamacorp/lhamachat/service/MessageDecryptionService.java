package com.lhamacorp.lhamachat.service;

import com.lhamacorp.lhamachat.domain.Message;
import lombok.AllArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
public class MessageDecryptionService {

    private final EncryptionService encryptionService;

    @Cacheable(value = "decryptedMessages", key = "#message.id()")
    public String getDecryptedMessage(Message message, String chatId) {
        return encryptionService.decryptMessage(message.message(), chatId);
    }

    public String encryptMessage(String message, String chatId) {
        return encryptionService.encryptMessage(message, chatId);
    }

}