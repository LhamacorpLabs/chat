package com.lhamacorp.lhamachat.service;

import com.github.f4b6a3.ulid.Ulid;
import com.lhamacorp.lhamachat.api.dto.MessageResponse;
import com.lhamacorp.lhamachat.api.dto.PagedMessageResponse;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.Message;
import com.lhamacorp.lhamachat.repository.MessageRepository;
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
    private final MessageDecryptionService messageDecryptionService;

    public MessageService(MessageRepository repository, ChatService chatService, MessageDecryptionService messageDecryptionService) {
        this.repository = repository;
        this.chatService = chatService;
        this.messageDecryptionService = messageDecryptionService;
    }

    public PagedMessageResponse get(String chatId, int limit, String before, String after) {
        chatService.validateChatMembership(chatId, UserContextHolder.get().id());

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
            String decryptedContent = messageDecryptionService.getDecryptedMessage(message, chatId);

            return new MessageResponse(
                    message.id(),
                    message.chatId(),
                    message.userId(),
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
        chatService.validateChatMembership(chatId, userId);

        String encryptedMessage = messageDecryptionService.encryptMessage(message, chatId);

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
                message,
                saved.createdAt()
        );
    }

}
