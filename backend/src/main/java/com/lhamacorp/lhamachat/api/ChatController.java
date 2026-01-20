package com.lhamacorp.lhamachat.api;

import com.lhamacorp.lhamachat.api.dto.ChatCreateRequest;
import com.lhamacorp.lhamachat.api.dto.ChatMetadataResponse;
import com.lhamacorp.lhamachat.api.dto.InvitationResponse;
import com.lhamacorp.lhamachat.api.dto.RedeemInvitationRequest;
import com.lhamacorp.lhamachat.domain.Chat;
import com.lhamacorp.lhamachat.service.ChatService;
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

    @PostMapping("{id}/invitations")
    public ResponseEntity<InvitationResponse> generateInvitation(@PathVariable String id) {
        InvitationResponse invitation = service.generateInvitation(id);
        return ResponseEntity.status(CREATED).body(invitation);
    }

    @GetMapping("{id}/invitations")
    public ResponseEntity<List<InvitationResponse>> listInvitations(@PathVariable String id) {
        List<InvitationResponse> invitations = service.listInvitations(id);
        return ResponseEntity.ok(invitations);
    }

    @PostMapping("invitations/redeem")
    public ResponseEntity<Chat> redeemInvitation(@RequestBody RedeemInvitationRequest request) {
        Chat chat = service.redeemInvitation(request.code());
        return ResponseEntity.ok(chat);
    }

    @DeleteMapping("{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        service.delete(id);
        return ResponseEntity.ok().build();
    }

}
