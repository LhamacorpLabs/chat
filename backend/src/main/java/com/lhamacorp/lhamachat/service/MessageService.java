package com.lhamacorp.lhamachat.service;

import com.github.f4b6a3.ulid.Ulid;
import com.lhamacorp.lhamachat.api.dto.MessageResponse;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.Message;
import com.lhamacorp.lhamachat.repository.MessageRepository;
import lombok.AllArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;

import static com.github.f4b6a3.ulid.UlidCreator.getUlid;
import static java.time.Instant.now;

@Service
@AllArgsConstructor
public class MessageService {

    private final MessageRepository repository;
    private final ChatService chatService;
    private final EncryptionService encryptionService;

    @Cacheable(value = "messages", key = "#chatId")
    public List<MessageResponse> get(String chatId) {
        chatService.validateChatMembership(chatId, UserContextHolder.get().getId());

        List<Message> messages = repository.findAllByChatId(chatId);

        return messages.stream().map(message -> {
            String decryptedContent = encryptionService.decryptMessage(message.message(), chatId);

            return new MessageResponse(
                    message.id(),
                    message.chatId(),
                    message.userId(),
                    decryptedContent,
                    message.createdAt()
            );
        }).toList();
    }

    @CacheEvict(value = {"messages"}, key = "#chatId")
    public MessageResponse save(String chatId, String message) {
        String userId = UserContextHolder.get().getId();
        chatService.validateChatMembership(chatId, userId);

        String encryptedMessage = encryptionService.encryptMessage(message, chatId);

        Ulid id = getUlid();
        Message toSave = new Message(
                id.toString(),
                chatId,
                userId,
                encryptedMessage,
                now()
        );

        Message saved = repository.save(toSave);

        return new MessageResponse(
                saved.id(),
                saved.chatId(),
                saved.userId(),
                message,
                saved.createdAt()
        );
    }

}
