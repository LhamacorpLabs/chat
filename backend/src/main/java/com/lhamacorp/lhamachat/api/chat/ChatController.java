package com.lhamacorp.lhamachat.api.chat;

import com.lhamacorp.lhamachat.api.chat.dto.ChatCreateRequest;
import com.lhamacorp.lhamachat.api.chat.dto.ChatMetadataResponse;
import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.chat.Member;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static org.springframework.http.HttpStatus.CREATED;

@RestController
@RequestMapping("api/chats")
@CrossOrigin
public class ChatController {

    private final ChatService service;

    public ChatController(ChatService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<List<Chat>> get() {
        return ResponseEntity.ok(service.get());
    }

    @GetMapping("{id}")
    public ResponseEntity<Chat> get(@PathVariable String id) {
        return ResponseEntity.ok(service.get(id));
    }

    @PostMapping
    public ResponseEntity<Chat> create(@RequestBody ChatCreateRequest request) {
        return ResponseEntity.status(CREATED).body(service.create(request.name()));
    }

    @GetMapping("{id}/metadata")
    public ResponseEntity<ChatMetadataResponse> getMetadata(@PathVariable String id) {
        Chat chat = service.getMetadata(id);
        return ResponseEntity.ok(new ChatMetadataResponse(chat.id(), chat.lastMessageAt()));
    }

    @GetMapping("{id}/members")
    public ResponseEntity<List<Member>> removeMember(@PathVariable String id) {
        return ResponseEntity.ok(service.getMembers(id));
    }

    @PutMapping("{id}/members/{memberId}/remove")
    public ResponseEntity<Chat> removeMember(@PathVariable String id, @PathVariable String memberId) {
        return ResponseEntity.ok(service.removeMemberOrLeave(id, memberId));
    }

    @DeleteMapping("{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        service.delete(id);
        return ResponseEntity.ok().build();
    }

}
