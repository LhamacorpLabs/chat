package com.lhamacorp.lhamachat.service.message;

import com.github.f4b6a3.ulid.Ulid;
import com.lhamacorp.lhamachat.api.message.dto.MessageResponse;
import com.lhamacorp.lhamachat.api.message.dto.PagedMessageResponse;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.chat.Member;
import com.lhamacorp.lhamachat.domain.message.Message;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.exception.NotFoundException;
import com.lhamacorp.lhamachat.repository.message.MessageRepository;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static com.github.f4b6a3.ulid.UlidCreator.getUlid;
import static java.time.Instant.now;

@Service
public class MessageService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_MESSAGE_LENGTH = 10_000;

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
        Message message = repository.findById(messageId)
                .filter(m -> chatId.equals(m.chatId()))
                .orElseThrow(() -> new NotFoundException("Message not found"));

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

        if (limit < 1) {
            throw new BadRequestException("limit must be at least 1");
        }
        limit = Math.min(limit, MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(0, limit + 1);

        // Cursors are message ids; timestamp cursors from older clients still work.
        List<Message> messages;
        boolean hasMore;

        if (after != null) {
            messages = Ulid.isValid(after)
                    ? repository.findByChatIdAndIdGreaterThanOrderByIdAsc(chatId, normalizeUlid(after), pageable)
                    : repository.findByChatIdAndCreatedAtGreaterThanOrderByCreatedAtAscIdAsc(chatId, parseTimestampCursor(after), pageable);
            hasMore = messages.size() > limit;
            // Keep the messages nearest the cursor, returned newest first.
            messages = new ArrayList<>(messages.subList(0, Math.min(limit, messages.size())));
            Collections.reverse(messages);
        } else {
            if (before != null) {
                messages = Ulid.isValid(before)
                        ? repository.findByChatIdAndIdLessThanOrderByIdDesc(chatId, normalizeUlid(before), pageable)
                        : repository.findByChatIdAndCreatedAtLessThanOrderByCreatedAtDescIdDesc(chatId, parseTimestampCursor(before), pageable);
            } else {
                messages = repository.findByChatIdOrderByIdDesc(chatId, pageable);
            }
            hasMore = messages.size() > limit;
            messages = messages.subList(0, Math.min(limit, messages.size()));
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
            nextCursor = messageResponses.getLast().id();
            prevCursor = messageResponses.getFirst().id();
        }

        return new PagedMessageResponse(messageResponses, nextCursor, prevCursor, hasMore);
    }

    public MessageResponse save(String chatId, String message) {
        if (message == null || message.isBlank()) {
            throw new BadRequestException("message must not be empty");
        }
        if (message.length() > MAX_MESSAGE_LENGTH) {
            throw new BadRequestException("message must be at most " + MAX_MESSAGE_LENGTH + " characters");
        }

        String userId = UserContextHolder.get().id();
        Chat chat = chatService.validateChatMembership(chatId, userId);

        String encryptedMessage = encryptService.encryptMessage(message, chatId);

        Ulid id = getUlid();
        Message toSave = new Message(id.toString(), chatId, userId, encryptedMessage, now());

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
                .filter(m -> chatId.equals(m.chatId()))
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

    private static String normalizeUlid(String cursor) {
        return Ulid.from(cursor).toString();
    }

    private static Instant parseTimestampCursor(String cursor) {
        try {
            return Instant.parse(cursor);
        } catch (Exception e) {
            throw new BadRequestException("Invalid cursor");
        }
    }

}
