package com.lhamacorp.lhamachat.api.message;

import com.lhamacorp.lhamachat.api.message.dto.CreateMessageRequest;
import com.lhamacorp.lhamachat.api.message.dto.FavoriteMessageResponse;
import com.lhamacorp.lhamachat.api.message.dto.MessageResponse;
import com.lhamacorp.lhamachat.api.message.dto.PagedMessageResponse;
import com.lhamacorp.lhamachat.service.message.FavoriteMessageService;
import com.lhamacorp.lhamachat.service.message.MessageService;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.ResponseEntity.ok;
import static org.springframework.http.ResponseEntity.status;

@RestController
@RequestMapping("api/chats/{chatId}/messages")
@CrossOrigin
public class MessageController {

    private final MessageService messageService;
    private final FavoriteMessageService favoriteMessageService;
    private final SimpMessagingTemplate messagingTemplate;

    public MessageController(MessageService messageService, FavoriteMessageService favoriteMessageService, SimpMessagingTemplate messagingTemplate) {
        this.messageService = messageService;
        this.favoriteMessageService = favoriteMessageService;
        this.messagingTemplate = messagingTemplate;
    }

    @GetMapping("{messageId}")
    public ResponseEntity<MessageResponse> get(@PathVariable String chatId, @PathVariable String messageId) {
        return ok(messageService.get(chatId, messageId));
    }

    @GetMapping
    public ResponseEntity<PagedMessageResponse> get(@PathVariable String chatId,
                                                    @RequestParam(defaultValue = "10") int limit,
                                                    @RequestParam(required = false) String before,
                                                    @RequestParam(required = false) String after) {
        return ok(messageService.get(chatId, limit, before, after));
    }

    @PostMapping
    public ResponseEntity<MessageResponse> save(@PathVariable String chatId, @RequestBody CreateMessageRequest request) {
        MessageResponse savedMessage = messageService.save(chatId, request.message());
        messagingTemplate.convertAndSend("/topic/chat/" + chatId, savedMessage);
        return status(CREATED).body(savedMessage);
    }

    @GetMapping("favorites")
    public ResponseEntity<List<FavoriteMessageResponse>> getFavorites(@PathVariable String chatId) {
        List<FavoriteMessageResponse> response = favoriteMessageService.findByChatId(chatId)
                .stream()
                .map(f -> new FavoriteMessageResponse(f.chatId(), f.messageId(), f.createdAt()))
                .toList();
        return ok(response);
    }

    @PutMapping("{messageId}/favorites")
    public ResponseEntity<FavoriteMessageResponse> favorite(@PathVariable String chatId, @PathVariable String messageId) {
        favoriteMessageService.toggleFavorite(chatId, messageId);
        return ok().build();
    }

    @DeleteMapping("{messageId}")
    public ResponseEntity<MessageResponse> delete(@PathVariable String chatId, @PathVariable String messageId) {
        return ok(messageService.delete(chatId, messageId));
    }

}
