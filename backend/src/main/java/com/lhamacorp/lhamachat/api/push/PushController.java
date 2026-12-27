package com.lhamacorp.lhamachat.api.push;

import com.lhamacorp.lhamachat.service.push.PushService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("api/push")
public class PushController {

    public record Keys(String p256dh, String auth) {
    }

    public record SubscribeRequest(String endpoint, Keys keys, List<String> mutedChatIds, Boolean hidePreview) {
    }

    private final PushService service;

    public PushController(PushService service) {
        this.service = service;
    }

    @GetMapping("key")
    public ResponseEntity<Map<String, String>> key() {
        return ResponseEntity.ok(Map.of("publicKey", service.publicKey()));
    }

    @PutMapping("subscriptions")
    public ResponseEntity<Void> subscribe(@RequestBody SubscribeRequest request) {
        Keys keys = request.keys() == null ? new Keys(null, null) : request.keys();
        service.subscribe(request.endpoint(), keys.p256dh(), keys.auth(), request.mutedChatIds(), request.hidePreview());
        return ResponseEntity.noContent().build();
    }
}
