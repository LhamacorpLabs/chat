package com.lhamacorp.lhamachat.api.push;

import com.lhamacorp.lhamachat.service.push.PushService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("api/push")
public class PushController {

    public record Keys(String p256dh, String auth) {
    }

    public record SubscribeRequest(String endpoint, Keys keys, List<String> mutedChatIds) {
    }

    public record UnsubscribeRequest(String endpoint) {
    }

    private final PushService service;

    public PushController(PushService service) {
        this.service = service;
    }

    /** A null key means the server has no VAPID keys, so clients don't offer notifications. */
    @GetMapping("key")
    public ResponseEntity<Map<String, String>> key() {
        Map<String, String> body = new HashMap<>();
        body.put("publicKey", service.publicKey());
        return ResponseEntity.ok(body);
    }

    @PutMapping("subscriptions")
    public ResponseEntity<Void> subscribe(@RequestBody SubscribeRequest request) {
        Keys keys = request.keys() == null ? new Keys(null, null) : request.keys();
        service.subscribe(request.endpoint(), keys.p256dh(), keys.auth(), request.mutedChatIds());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("subscriptions")
    public ResponseEntity<Void> unsubscribe(@RequestBody UnsubscribeRequest request) {
        service.unsubscribe(request.endpoint());
        return ResponseEntity.noContent().build();
    }
}
