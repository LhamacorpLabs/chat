package com.lhamacorp.lhamachat.api.chat;

import com.lhamacorp.lhamachat.api.chat.dto.InvitationResponse;
import com.lhamacorp.lhamachat.api.chat.dto.RedeemInvitationRequest;
import com.lhamacorp.lhamachat.config.RateLimiter;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.exception.TooManyRequestsException;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.List;

import static org.springframework.http.HttpStatus.CREATED;

@RestController
@RequestMapping("api/chats")
public class InvitationController {

    private final ChatService service;

    private final RateLimiter redeemLimiter = new RateLimiter(10, Duration.ofMinutes(10));

    public InvitationController(ChatService service) {
        this.service = service;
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
        if (!redeemLimiter.tryAcquire(UserContextHolder.get().id())) {
            throw new TooManyRequestsException("Too many invitation attempts, try again in a few minutes");
        }
        Chat chat = service.redeemInvitation(request.code());
        return ResponseEntity.ok(chat);
    }

}
