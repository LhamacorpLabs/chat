package com.lhamacorp.lhamachat.service.message;

import com.github.f4b6a3.ulid.Ulid;
import com.lhamacorp.lhamachat.api.message.dto.MessageResponse;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.message.ReactMessage;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.repository.message.ReactMessageRepository;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

import static com.github.f4b6a3.ulid.UlidCreator.getUlid;
import static java.time.Instant.now;

@Service
public class ReactMessageService {

    private final MessageService messageService;
    private final ChatService chatService;
    private final ReactMessageRepository repository;

    public ReactMessageService(MessageService messageService, ChatService chatService, ReactMessageRepository repository) {
        this.messageService = messageService;
        this.chatService = chatService;
        this.repository = repository;
    }

    public List<ReactMessage> findReacts(String chatId, String messageId) {
        chatService.validateChatMembership(chatId, UserContextHolder.get().id());
        return repository.findAllByChatIdAndMessageId(chatId, messageId);
    }

    /**
     * All reactions in a chat, or only those on messages from {@code fromMessageId} onwards.
     * Message ids are ULIDs, so they sort by creation time: passing the oldest loaded
     * message returns the reactions for everything a client has on screen in one query.
     */
    public List<ReactMessage> findChatReacts(String chatId, String fromMessageId) {
        chatService.validateChatMembership(chatId, UserContextHolder.get().id());

        if (fromMessageId == null || fromMessageId.isBlank()) {
            return repository.findAllByChatId(chatId);
        }
        return repository.findAllByChatIdAndMessageIdGreaterThanEqual(chatId, fromMessageId);
    }

    public void react(String chatId, String messageId, String type) {
        String userId = UserContextHolder.get().id();

        if (type == null) {
            repository.deleteByMessageIdAndUserId(messageId, userId);
            return;
        }

        ReactMessage.Type reactionType = parseType(type);
        MessageResponse message = messageService.get(chatId, messageId);
        Optional<ReactMessage> current = repository.findByChatIdAndMessageIdAndUserId(message.chatId(), message.id(), userId);

        if (current.isPresent()) {
            repository.save(new ReactMessage(current.get().id(), current.get().chatId(), current.get().messageId(), current.get().userId(), reactionType, now()));
        } else {
            Ulid id = getUlid();
            repository.save(new ReactMessage(id.toString(), message.chatId(), message.id(), userId, reactionType, now()));
        }
    }

    private static ReactMessage.Type parseType(String type) {
        try {
            return ReactMessage.Type.valueOf(type);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Unknown reaction type: " + type);
        }
    }

}
