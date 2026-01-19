package com.lhamacorp.lhamachat.api;

import com.lhamacorp.lhamachat.api.dto.CreateMessageRequest;
import com.lhamacorp.lhamachat.api.dto.MessageResponse;
import com.lhamacorp.lhamachat.service.MessageService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static org.springframework.http.HttpStatus.CREATED;

@RestController
@RequestMapping("api/chats/{chatId}/messages")
@AllArgsConstructor
@CrossOrigin
public class MessageController {

    private final MessageService service;

    @GetMapping
    public ResponseEntity<List<MessageResponse>> get(@PathVariable String chatId) {
        return ResponseEntity.ok(service.get(chatId));
    }

    @PostMapping
    public ResponseEntity<MessageResponse> save(@PathVariable String chatId, @RequestBody CreateMessageRequest request) {
        return ResponseEntity.status(CREATED).body(service.save(chatId, request.message()));
    }

}
