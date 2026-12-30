package com.lhamacorp.lhamachat.service.message;

import com.lhamacorp.lhamachat.api.message.dto.ChangesResponse;
import com.lhamacorp.lhamachat.api.message.dto.MessageResponse;
import com.lhamacorp.lhamachat.api.message.dto.PagedMessageResponse;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.chat.Member;
import com.lhamacorp.lhamachat.domain.message.ChatEntry;
import com.lhamacorp.lhamachat.domain.message.Message;
import com.lhamacorp.lhamachat.domain.message.ReactionType;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.exception.ConflictException;
import com.lhamacorp.lhamachat.exception.NotFoundException;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import com.lhamacorp.lhamachat.service.image.ImageService;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class MessageService {

    static final int MAX_CHANGES = 200;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_MESSAGE_LENGTH = 10_000;
    private static final String DELETED_MESSAGE = "[deleted message]";
    private static final Pattern UUID = Pattern.compile("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");

    private final ChatLog log;
    private final ChatService chatService;
    private final MessageDecryptionService encryptService;
    private final ImageService imageService;

    public MessageService(ChatLog log,
                          ChatService chatService,
                          MessageDecryptionService encryptService,
                          ImageService imageService) {
        this.log = log;
        this.chatService = chatService;
        this.encryptService = encryptService;
        this.imageService = imageService;
    }

    /** {@code isNew} is false when the device repeated a message that was already saved. */
    public record Sent(MessageResponse message, boolean isNew) {
    }

    public MessageResponse get(String chatId, String messageId) {
        Chat chat = chatService.validateChatMembership(chatId, UserContextHolder.get().id());
        long version = log.last(chatId);
        return toResponse(find(chatId, messageId), version, chat);
    }

    /** The messages before the one numbered {@code before}, or the newest ones. */
    public PagedMessageResponse page(String chatId, int limit, Long before) {
        Chat chat = chatService.validateChatMembership(chatId, UserContextHolder.get().id());
        if (limit < 1) {
            throw new BadRequestException("limit must be at least 1");
        }
        limit = Math.min(limit, MAX_PAGE_SIZE);

        long version = log.last(chatId);
        List<Message> messages = log.messagesBefore(chatId, before, limit + 1);
        boolean hasMore = messages.size() > limit;
        return new PagedMessageResponse(
                messages.stream().limit(limit).map(message -> toResponse(message, version, chat)).toList(),
                version, hasMore);
    }

    /** The messages sent or changed since the entry numbered {@code after}, as they are now. */
    public ChangesResponse changes(String chatId, long after) {
        Chat chat = chatService.validateChatMembership(chatId, UserContextHolder.get().id());

        // Read before the messages: whatever changes in the meantime has a higher number.
        long version = log.last(chatId);
        List<ChatEntry> entries = log.entries(chatId, after, version, MAX_CHANGES + 1);
        if (entries.size() > MAX_CHANGES || after > version) {
            return new ChangesResponse(List.of(), version, true);
        }
        List<String> changed = entries.stream().map(ChatEntry::messageId).distinct().toList();
        return new ChangesResponse(
                log.findAll(changed).stream().map(message -> toResponse(message, version, chat)).toList(),
                version, false);
    }

    /** Safe to repeat with the same id until it is answered: the message is saved only once. */
    public Sent send(String chatId, String id, String text) {
        if (id == null || !UUID.matcher(id).matches()) {
            throw new BadRequestException("id must be a lowercase UUID");
        }
        if (text == null || text.isBlank()) {
            throw new BadRequestException("message must not be empty");
        }
        if (text.length() > MAX_MESSAGE_LENGTH) {
            throw new BadRequestException("message must be at most " + MAX_MESSAGE_LENGTH + " characters");
        }

        String userId = UserContextHolder.get().id();
        Chat chat = chatService.validateChatMembership(chatId, userId);

        // MongoDB keeps milliseconds only.
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Optional<Message> added = log.add(new Message(id, chatId, 0, userId,
                encryptService.encryptMessage(text, chatId), Map.of(), now));

        MessageResponse message = added.map(saved -> toResponse(saved, saved.n(), chat))
                .orElseGet(() -> alreadySent(chat, id, userId));
        imageService.attach(message.message(), chatId, id, userId);
        chatService.advance(chatId, message.version(), message.createdAt());

        return new Sent(message, added.isPresent());
    }

    public MessageResponse delete(String chatId, String messageId) {
        String userId = UserContextHolder.get().id();
        Chat chat = chatService.validateChatMembership(chatId, userId);
        if (!userId.equals(find(chatId, messageId).userId())) {
            throw new NotFoundException("Message not found");
        }

        MessageResponse deleted = change(chat, messageId,
                Update.update("message", encryptService.encryptMessage(DELETED_MESSAGE, chatId)));
        imageService.deleteForMessage(chatId, messageId);
        return deleted;
    }

    /** Sets the user's reaction to a message, or removes it if {@code type} is null. */
    public MessageResponse react(String chatId, String messageId, String type) {
        String userId = UserContextHolder.get().id();
        Chat chat = chatService.validateChatMembership(chatId, userId);

        String reaction = "reactions." + userId;
        return change(chat, messageId, type == null
                ? new Update().unset(reaction)
                : Update.update(reaction, parseType(type)));
    }

    private MessageResponse change(Chat chat, String messageId, Update update) {
        long n = log.change(chat.id(), messageId, update).orElseThrow(() -> new NotFoundException("Message not found"));
        // Read again after taking the number, so it includes every change with a lower one.
        MessageResponse changed = toResponse(find(chat.id(), messageId), n, chat);
        chatService.advance(chat.id(), n, null);
        return changed;
    }

    private MessageResponse alreadySent(Chat chat, String id, String userId) {
        // Answers and live messages always carry the number of their own entry: from the number after
        // the last one it knows, a client concludes that it missed nothing.
        return log.find(id)
                .filter(message -> message.chatId().equals(chat.id()) && message.userId().equals(userId))
                .map(message -> toResponse(message, message.n(), chat))
                .orElseThrow(() -> new ConflictException("This message id is already in use"));
    }

    private Message find(String chatId, String messageId) {
        return log.find(messageId)
                .filter(message -> chatId.equals(message.chatId()))
                .orElseThrow(() -> new NotFoundException("Message not found"));
    }

    private MessageResponse toResponse(Message message, long version, Chat chat) {
        return new MessageResponse(message.id(), message.chatId(), message.n(), version, message.userId(),
                mapUsername(message.userId(), chat), encryptService.getDecryptedMessage(message),
                message.reactions(), message.createdAt());
    }

    private static String mapUsername(String userId, Chat chat) {
        return chat.members().stream()
                .filter(member -> member.id().equals(userId))
                .findFirst()
                .map(Member::name)
                .orElse("[ex-member]");
    }

    private static ReactionType parseType(String type) {
        try {
            return ReactionType.valueOf(type);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Unknown reaction type: " + type);
        }
    }

}
