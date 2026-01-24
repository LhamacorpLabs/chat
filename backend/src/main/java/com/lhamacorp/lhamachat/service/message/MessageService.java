package com.lhamacorp.lhamachat.service.message;

import com.github.f4b6a3.ulid.Ulid;
import com.lhamacorp.lhamachat.api.message.dto.MessageResponse;
import com.lhamacorp.lhamachat.api.message.dto.PagedMessageResponse;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.chat.Member;
import com.lhamacorp.lhamachat.domain.message.Message;
import com.lhamacorp.lhamachat.exception.NotFoundException;
import com.lhamacorp.lhamachat.repository.message.MessageRepository;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

import static com.github.f4b6a3.ulid.UlidCreator.getUlid;
import static java.time.Instant.now;

@Service
public class MessageService {

    private final MessageRepository repository;
    private final ChatService chatService;
    private final MessageDecryptionService encryptService;

    public MessageService(MessageRepository repository, ChatService chatService, MessageDecryptionService encryptService) {
        this.repository = repository;
        this.chatService = chatService;
        this.encryptService = encryptService;
    }

    public MessageResponse get(String chatId, String messageId) {
        Chat chat = chatService.validateChatMembership(chatId, UserContextHolder.get().id());
        Message message = repository.findById(messageId).orElseThrow(() -> new NotFoundException("Message not found"));

        return new MessageResponse(
                message.id(),
                message.chatId(),
                message.userId(),
                mapUsername(message.userId(), chat),
                encryptService.getDecryptedMessage(message, message.chatId()),
                message.createdAt());
    }

    public PagedMessageResponse get(String chatId, int limit, String before, String after) {
        Chat chat = chatService.validateChatMembership(chatId, UserContextHolder.get().id());

        limit = Math.min(limit, 100);
        Pageable pageable = PageRequest.of(0, limit + 1);

        List<Message> messages;

        if (after != null) {
            messages = repository.findByChatIdAndIdGreaterThanOrderByIdAsc(chatId, after, pageable);
            Collections.reverse(messages);
        } else if (before != null) {
            messages = repository.findByChatIdAndIdLessThanOrderByIdDesc(chatId, before, pageable);
        } else {
            messages = repository.findByChatIdOrderByIdDesc(chatId, pageable);
        }

        boolean hasMore = messages.size() > limit;
        if (hasMore) {
            messages = messages.subList(0, limit);
        }

        List<MessageResponse> messageResponses = messages.stream().map(message -> {
            String decryptedContent = encryptService.getDecryptedMessage(message, chatId);

            return new MessageResponse(
                    message.id(),
                    message.chatId(),
                    message.userId(),
                    mapUsername(message.userId(), chat),
                    decryptedContent,
                    message.createdAt()
            );
        }).toList();

        String nextCursor = null;
        String prevCursor = null;

        if (!messageResponses.isEmpty()) {
            nextCursor = messageResponses.get(messageResponses.size() - 1).id();
            prevCursor = messageResponses.get(0).id();
        }

        return new PagedMessageResponse(messageResponses, nextCursor, prevCursor, hasMore);
    }

    public MessageResponse save(String chatId, String message) {
        String userId = UserContextHolder.get().id();
        Chat chat = chatService.validateChatMembership(chatId, userId);

        String encryptedMessage = encryptService.encryptMessage(message, chatId);

        Ulid id = getUlid();
        Message toSave = new Message(
                id.toString(),
                chatId,
                userId,
                encryptedMessage,
                now()
        );

        Message saved = repository.save(toSave);
        chatService.updateLastMessage(saved.chatId(), now());

        return new MessageResponse(
                saved.id(),
                saved.chatId(),
                saved.userId(),
                mapUsername(saved.userId(), chat),
                message,
                saved.createdAt()
        );
    }

    @CacheEvict(value = "decryptedMessages", key = "#messageId")
    public MessageResponse delete(String chatId, String messageId) {
        String userId = UserContextHolder.get().id();
        Chat chat = chatService.validateChatMembership(chatId, userId);

        String deletedMessage = "[deleted message]";

        Message updated = repository.findById(messageId)
                .filter(m -> m.userId().equals(userId))
                .map(m -> repository.save(new Message(
                        m.id(),
                        m.chatId(),
                        m.userId(),
                        encryptService.encryptMessage(deletedMessage, chatId),
                        m.createdAt()
                ))).orElseThrow(() -> new NotFoundException("Message not found"));

        return new MessageResponse(
                updated.id(),
                updated.chatId(),
                updated.userId(),
                mapUsername(updated.userId(), chat),
                deletedMessage,
                updated.createdAt()
        );
    }

    private String mapUsername(String userId, Chat chat) {
        return chat.members().stream()
                .filter(member -> member.id().equals(userId))
                .findFirst()
                .map(Member::name)
                .orElse("[ex-member]");
    }

}
