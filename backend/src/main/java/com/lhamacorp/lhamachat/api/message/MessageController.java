package com.lhamacorp.lhamachat.api.message;

import com.lhamacorp.lhamachat.api.message.dto.CreateMessageRequest;
import com.lhamacorp.lhamachat.api.message.dto.MessageResponse;
import com.lhamacorp.lhamachat.api.message.dto.PagedMessageResponse;
import com.lhamacorp.lhamachat.service.message.MessageService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import static org.springframework.http.HttpStatus.CREATED;

@RestController
@RequestMapping("api/chats/{chatId}/messages")
@CrossOrigin
public class MessageController {

    private final MessageService service;

    public MessageController(MessageService service) {
        this.service = service;
    }

    @GetMapping("{messageId}")
    public ResponseEntity<MessageResponse> get(@PathVariable String chatId, @PathVariable String messageId) {
        return ResponseEntity.ok(service.get(chatId, messageId));
    }

    @GetMapping
    public ResponseEntity<PagedMessageResponse> get(@PathVariable String chatId,
                                                    @RequestParam(defaultValue = "10") int limit,
                                                    @RequestParam(required = false) String before,
                                                    @RequestParam(required = false) String after) {
        return ResponseEntity.ok(service.get(chatId, limit, before, after));
    }

    @PostMapping
    public ResponseEntity<MessageResponse> save(@PathVariable String chatId, @RequestBody CreateMessageRequest request) {
        return ResponseEntity.status(CREATED).body(service.save(chatId, request.message()));
    }

    @DeleteMapping("{messageId}")
    public ResponseEntity<MessageResponse> delete(@PathVariable String chatId, @PathVariable String messageId) {
        return ResponseEntity.ok(service.delete(chatId, messageId));
    }

}
