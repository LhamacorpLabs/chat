package com.lhamacorp.lhamachat.api.presence;

import com.lhamacorp.lhamachat.service.presence.PresenceService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
public class PresenceController {

    public record ReadRequest(Instant lastReadAt) {
    }

    private final PresenceService service;

    public PresenceController(PresenceService service) {
        this.service = service;
    }

    @PutMapping("api/chats/{chatId}/read")
    public ResponseEntity<Void> read(@PathVariable String chatId, @RequestBody ReadRequest request) {
        service.markRead(chatId, request.lastReadAt());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("api/presence/{deviceId}")
    public ResponseEntity<Void> active(@PathVariable String deviceId) {
        service.markActive(deviceId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("api/presence/{deviceId}")
    public ResponseEntity<Void> inactive(@PathVariable String deviceId) {
        service.markInactive(deviceId);
        return ResponseEntity.noContent().build();
    }
}
