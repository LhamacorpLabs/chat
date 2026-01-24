package com.lhamacorp.lhamachat.service.message;

import com.github.f4b6a3.ulid.Ulid;
import com.lhamacorp.lhamachat.api.message.dto.MessageResponse;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.message.FavoriteMessage;
import com.lhamacorp.lhamachat.repository.message.FavoriteMessageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static com.github.f4b6a3.ulid.UlidCreator.getUlid;
import static java.time.Instant.now;

@Service
public class FavoriteMessageService {

    private final MessageService messageService;
    private final FavoriteMessageRepository repository;

    public FavoriteMessageService(MessageService messageService, FavoriteMessageRepository repository) {
        this.messageService = messageService;
        this.repository = repository;
    }

    public List<FavoriteMessage> findByChatId(String chatId) {
        String userId = UserContextHolder.get().id();
        return repository.findAllByChatIdAndUserId(chatId, userId);
    }

    @Transactional
    public void toggleFavorite(String chatId, String messageId) {
        String userId = UserContextHolder.get().id();
        MessageResponse message = messageService.get(chatId, messageId);

        if (repository.existsByMessageIdAndUserId(message.id(), userId)) {
            repository.deleteByMessageIdAndUserId(message.id(), userId);
        } else {
            Ulid id = getUlid();
            repository.save(new FavoriteMessage(id.toString(), message.chatId(), message.id(), userId, now()));
        }
    }

}
