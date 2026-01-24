package com.lhamacorp.lhamachat.api.message;

import com.lhamacorp.lhamachat.api.message.dto.CreateMessageRequest;
import com.lhamacorp.lhamachat.api.message.dto.FavoriteMessageResponse;
import com.lhamacorp.lhamachat.api.message.dto.MessageResponse;
import com.lhamacorp.lhamachat.api.message.dto.PagedMessageResponse;
import com.lhamacorp.lhamachat.service.message.FavoriteMessageService;
import com.lhamacorp.lhamachat.service.message.MessageService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import static org.springframework.http.HttpStatus.CREATED;

@RestController
@RequestMapping("api/chats/{chatId}/messages")
@CrossOrigin
public class MessageController {

    private final MessageService messageService;
    private final FavoriteMessageService favoriteMessageService;

    public MessageController(MessageService messageService, FavoriteMessageService favoriteMessageService) {
        this.messageService = messageService;
        this.favoriteMessageService = favoriteMessageService;
    }

    @GetMapping("{messageId}")
    public ResponseEntity<MessageResponse> get(@PathVariable String chatId, @PathVariable String messageId) {
        return ResponseEntity.ok(messageService.get(chatId, messageId));
    }

    @GetMapping
    public ResponseEntity<PagedMessageResponse> get(@PathVariable String chatId,
                                                    @RequestParam(defaultValue = "10") int limit,
                                                    @RequestParam(required = false) String before,
                                                    @RequestParam(required = false) String after) {
        return ResponseEntity.ok(messageService.get(chatId, limit, before, after));
    }

    @PostMapping
    public ResponseEntity<MessageResponse> save(@PathVariable String chatId, @RequestBody CreateMessageRequest request) {
        return ResponseEntity.status(CREATED).body(messageService.save(chatId, request.message()));
    }

    @PutMapping("{messageId}/favorite")
    public ResponseEntity<FavoriteMessageResponse> favorite(@PathVariable String chatId, @PathVariable String messageId) {
        favoriteMessageService.toggleFavorite(chatId, messageId);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("{messageId}")
    public ResponseEntity<MessageResponse> delete(@PathVariable String chatId, @PathVariable String messageId) {
        return ResponseEntity.ok(messageService.delete(chatId, messageId));
    }

}
