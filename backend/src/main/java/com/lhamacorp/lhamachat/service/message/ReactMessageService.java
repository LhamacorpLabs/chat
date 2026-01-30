package com.lhamacorp.lhamachat.service.message;

import com.github.f4b6a3.ulid.Ulid;
import com.lhamacorp.lhamachat.api.message.dto.MessageResponse;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.message.ReactMessage;
import com.lhamacorp.lhamachat.repository.message.ReactMessageRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

import static com.github.f4b6a3.ulid.UlidCreator.getUlid;
import static com.lhamacorp.lhamachat.domain.message.ReactMessage.Type.valueOf;
import static java.time.Instant.now;

@Service
public class ReactMessageService {

    private final MessageService messageService;
    private final ReactMessageRepository repository;

    public ReactMessageService(MessageService messageService, ReactMessageRepository repository) {
        this.messageService = messageService;
        this.repository = repository;
    }

    public List<ReactMessage> findReacts(String chatId, String messageId) {
        return repository.findAllByChatIdAndMessageId(chatId, messageId);
    }

    public void react(String chatId, String messageId, String type) {
        String userId = UserContextHolder.get().id();

        if (type == null) {
            repository.deleteByMessageIdAndUserId(messageId, userId);
            return;
        }

        MessageResponse message = messageService.get(chatId, messageId);
        Optional<ReactMessage> current = repository.findByChatIdAndMessageIdAndUserId(message.chatId(), message.id(), userId);

        if (current.isPresent()) {
            repository.save(new ReactMessage(current.get().id(), current.get().chatId(), current.get().messageId(), current.get().userId(), valueOf(type), now()));
        } else {
            Ulid id = getUlid();
            repository.save(new ReactMessage(id.toString(), message.chatId(), message.id(), userId, valueOf(type), now()));
        }
    }

}
